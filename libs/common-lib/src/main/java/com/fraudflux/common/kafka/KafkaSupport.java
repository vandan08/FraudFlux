package com.fraudflux.common.kafka;

import com.fraudflux.common.constants.KafkaTopics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared Kafka wiring for every FraudFlux service.
 *
 * Centralises the three reliability guarantees the pipeline depends on:
 *
 *   1. Idempotent producers — `enable.idempotence` + `acks=all`, so a broker-side
 *      retry cannot duplicate or reorder a record within a partition.
 *   2. Poison-pill isolation — values are read through an {@link ErrorHandlingDeserializer},
 *      so a malformed payload surfaces as a handled exception instead of a
 *      consumer that crash-loops on the same offset forever.
 *   3. Dead letter queues — after the retry budget is exhausted the record is
 *      published to `{original-topic}.dlq` with the failure headers attached,
 *      rather than being logged and dropped.
 */
public final class KafkaSupport {

    private static final Logger log = LoggerFactory.getLogger(KafkaSupport.class);

    /** Retry budget applied before a record is routed to its DLQ. */
    public static final long RETRY_INTERVAL_MS = 1000L;
    public static final long MAX_RETRIES = 3L;

    private KafkaSupport() {}

    // ──────────────────────────── Producers ────────────────────────────

    public static Map<String, Object> producerProps(String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.RETRIES_CONFIG, 3);
        config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        config.put(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 5);
        return config;
    }

    public static <T> ProducerFactory<String, T> producerFactory(String bootstrapServers) {
        return new DefaultKafkaProducerFactory<>(producerProps(bootstrapServers));
    }

    /**
     * Producer for dead letter records. A record that failed to deserialize is
     * republished as the original raw {@code byte[]}; everything else is
     * serialized as JSON — hence the by-type delegation.
     */
    public static ProducerFactory<String, Object> dlqProducerFactory(String bootstrapServers) {
        // LinkedHashMap: byte[] must be matched before the Object catch-all.
        LinkedHashMap<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
        delegates.put(byte[].class, new ByteArraySerializer());
        delegates.put(Object.class, new JsonSerializer<>());

        return new DefaultKafkaProducerFactory<>(producerProps(bootstrapServers),
                new StringSerializer(),
                new DelegatingByTypeSerializer(delegates, true));
    }

    // ──────────────────────────── Consumers ────────────────────────────

    /**
     * Consumer factory whose value deserializer is wrapped so that a poison pill
     * becomes a {@link DeserializationException} the error handler can route to a DLQ.
     */
    public static <T> ConsumerFactory<String, T> consumerFactory(String bootstrapServers,
                                                                 String groupId,
                                                                 Class<T> type) {
        Map<String, Object> config = new HashMap<>();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        JsonDeserializer<T> jsonDeserializer = new JsonDeserializer<>(type);
        jsonDeserializer.addTrustedPackages("com.fraudflux.*");
        // Each listener is bound to one concrete type, so the target type wins over
        // whatever __TypeId__ header the producing service happened to send.
        jsonDeserializer.setUseTypeHeaders(false);

        return new DefaultKafkaConsumerFactory<>(config,
                new StringDeserializer(),
                new ErrorHandlingDeserializer<>(jsonDeserializer));
    }

    /**
     * Listener container factory with retry-then-DLQ semantics.
     * Deserialization failures skip the retries — replaying a malformed payload
     * three times cannot make it parse.
     */
    public static <T> ConcurrentKafkaListenerContainerFactory<String, T> listenerFactory(
            ConsumerFactory<String, T> consumerFactory,
            KafkaOperations<String, Object> dlqTemplate) {

        ConcurrentKafkaListenerContainerFactory<String, T> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(dlqErrorHandler(dlqTemplate));
        return factory;
    }

    public static DefaultErrorHandler dlqErrorHandler(KafkaOperations<String, Object> dlqTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                dlqTemplate,
                (record, exception) -> {
                    String dlq = KafkaTopics.dlqFor(record.topic());
                    log.error("Routing record from {}-{}@{} to {} after {} failed attempts: {}",
                            record.topic(), record.partition(), record.offset(), dlq,
                            MAX_RETRIES + 1, exception.getMessage());
                    // -1: let the broker choose the DLQ partition, since the DLQ
                    // may have a different partition count than the source topic.
                    return new TopicPartition(dlq, -1);
                });

        DefaultErrorHandler handler = new DefaultErrorHandler(
                recoverer, new FixedBackOff(RETRY_INTERVAL_MS, MAX_RETRIES));
        handler.addNotRetryableExceptions(DeserializationException.class);
        return handler;
    }
}
