import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Subject, of } from 'rxjs';
import { AppComponent } from './app.component';
import { TransactionService } from './services/transaction.service';
import { WebSocketService } from './services/websocket.service';
import { Transaction } from './models/transaction.model';

/**
 * The dashboard is eventually consistent: a transaction lands as PENDING and
 * is amended later by a WebSocket push. These tests cover that transition and
 * the derived stats, which is where the UI logic actually lives.
 */
describe('AppComponent', () => {
  let fixture: ComponentFixture<AppComponent>;
  let component: AppComponent;
  let messages$: Subject<Transaction>;
  let connected$: Subject<boolean>;

  const pending: Transaction = {
    transactionId: 'txn-1', userId: 'user-001', status: 'PENDING',
    riskScore: 0, fraudFlags: [], reason: ''
  };

  const wsStub = {
    connect: jasmine.createSpy('connect'),
    disconnect: jasmine.createSpy('disconnect'),
    get messages$() { return messages$.asObservable(); },
    get connected$() { return connected$.asObservable(); }
  };

  const txnStub = {
    getAllTransactions: () => of([pending]),
    getTransaction: (id: string) => of(pending),
    submitTransaction: () => of({ transactionId: 'txn-2', status: 'PENDING', message: 'ok' })
  };

  beforeEach(async () => {
    messages$ = new Subject<Transaction>();
    connected$ = new Subject<boolean>();

    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        { provide: TransactionService, useValue: txnStub },
        { provide: WebSocketService, useValue: wsStub }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(AppComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => fixture.destroy());

  it('renders transactions loaded from the read model', () => {
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(component.transactions.length).toBe(1);
    expect(text).toContain('PENDING');
  });

  it('opens the WebSocket on init', () => {
    expect(wsStub.connect).toHaveBeenCalled();
  });

  it('moves a PENDING transaction to APPROVED when a push arrives', () => {
    messages$.next({
      transactionId: 'txn-1', userId: 'user-001', status: 'APPROVED',
      riskScore: 12, fraudFlags: [], reason: 'within acceptable range'
    });
    fixture.detectChanges();

    expect(component.transactions[0].status).toBe('APPROVED');
    expect(component.approvedCount).toBe(1);
    expect(component.pendingCount).toBe(0);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('APPROVED');
  });

  it('keeps a pushed transaction it has never seen before', () => {
    messages$.next({
      transactionId: 'txn-unseen', userId: 'user-002', status: 'REJECTED',
      riskScore: 88, fraudFlags: ['VELOCITY_BREACH'], reason: 'risk score too high'
    });

    expect(component.transactions.length).toBe(2);
    expect(component.rejectedCount).toBe(1);
  });

  it('reflects connection state from the socket', () => {
    connected$.next(true);
    expect(component.wsConnected).toBeTrue();

    connected$.next(false);
    expect(component.wsConnected).toBeFalse();
  });

  it('averages risk only over scored transactions', () => {
    messages$.next({ ...pending, transactionId: 'txn-1', riskScore: 40, status: 'APPROVED' });
    messages$.next({
      transactionId: 'txn-3', userId: 'u', status: 'PENDING',
      riskScore: 0, fraudFlags: [], reason: ''
    });

    expect(component.avgRiskScore).toBe(40);
  });

  it('maps risk scores to severity classes', () => {
    expect(component.getRiskLevel(80)).toBe('risk-high');
    expect(component.getRiskLevel(50)).toBe('risk-medium');
    expect(component.getRiskLevel(10)).toBe('risk-low');
  });
});
