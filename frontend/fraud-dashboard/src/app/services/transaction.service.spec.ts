import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TransactionService } from './transaction.service';
import { Transaction } from '../models/transaction.model';

describe('TransactionService', () => {
  let service: TransactionService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [TransactionService, provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(TransactionService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('posts submissions to the gateway write path', () => {
    const request = { userId: 'user-001', amount: 5000, location: 'India' };

    service.submitTransaction(request).subscribe(response => {
      expect(response.status).toBe('PENDING');
    });

    const req = httpMock.expectOne('/api/v1/transactions');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    req.flush({ transactionId: 'txn-1', status: 'PENDING', message: 'ok' });
  });

  it('reads a single transaction from the audit read model', () => {
    const expected: Transaction = {
      transactionId: 'txn-1', userId: 'user-001', status: 'APPROVED',
      riskScore: 12, fraudFlags: [], reason: 'within range'
    };

    service.getTransaction('txn-1').subscribe(txn => expect(txn).toEqual(expected));

    const req = httpMock.expectOne('/api/v1/transactions/txn-1');
    expect(req.request.method).toBe('GET');
    req.flush(expected);
  });

  it('lists all transactions', () => {
    service.getAllTransactions().subscribe(list => expect(list.length).toBe(2));

    const req = httpMock.expectOne('/api/v1/transactions');
    expect(req.request.method).toBe('GET');
    req.flush([{ transactionId: 'a' }, { transactionId: 'b' }]);
  });
});
