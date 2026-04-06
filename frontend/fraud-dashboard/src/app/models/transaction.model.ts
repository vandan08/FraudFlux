export interface Transaction {
  transactionId: string;
  userId: string;
  status: string;
  riskScore: number;
  fraudFlags: string[];
  reason: string;
}

export interface TransactionRequest {
  userId: string;
  amount: number;
  location: string;
}

export interface SubmitResponse {
  transactionId: string;
  status: string;
  message: string;
}
