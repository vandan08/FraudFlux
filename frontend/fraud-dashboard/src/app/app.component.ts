import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TransactionService } from './services/transaction.service';
import { WebSocketService } from './services/websocket.service';
import { Transaction, TransactionRequest } from './models/transaction.model';
import { Subscription, interval } from 'rxjs';
import { switchMap } from 'rxjs/operators';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css'
})
export class AppComponent implements OnInit, OnDestroy {
  // Form fields
  userId = '';
  amount: number | null = null;
  location = '';
  submitting = false;
  submitMessage = '';
  submitError = '';

  // Dashboard
  transactions: Transaction[] = [];
  loading = true;
  wsConnected = false;

  // Subscriptions
  private wsSub?: Subscription;
  private pollSub?: Subscription;
  private statusSub?: Subscription;

  // Stats
  get totalTransactions(): number { return this.transactions.length; }
  get approvedCount(): number { return this.transactions.filter(t => t.status === 'APPROVED').length; }
  get rejectedCount(): number { return this.transactions.filter(t => t.status === 'REJECTED').length; }
  get pendingCount(): number { return this.transactions.filter(t => t.status === 'PENDING').length; }
  get avgRiskScore(): number {
    const scored = this.transactions.filter(t => t.riskScore > 0);
    if (scored.length === 0) return 0;
    return Math.round(scored.reduce((sum, t) => sum + t.riskScore, 0) / scored.length * 100) / 100;
  }

  constructor(
    private txnService: TransactionService,
    private wsService: WebSocketService
  ) {}

  ngOnInit(): void {
    this.loadTransactions();
    this.connectWebSocket();
    this.startPolling();
  }

  ngOnDestroy(): void {
    this.wsSub?.unsubscribe();
    this.pollSub?.unsubscribe();
    this.statusSub?.unsubscribe();
    this.wsService.disconnect();
  }

  submitTransaction(): void {
    if (!this.userId || !this.amount || !this.location) return;

    this.submitting = true;
    this.submitMessage = '';
    this.submitError = '';

    const request: TransactionRequest = {
      userId: this.userId,
      amount: this.amount,
      location: this.location
    };

    this.txnService.submitTransaction(request).subscribe({
      next: (response) => {
        this.submitMessage = `Transaction ${response.transactionId} submitted — Status: PENDING`;
        this.submitting = false;

        // Add to local list immediately with PENDING status
        const pendingTxn: Transaction = {
          transactionId: response.transactionId,
          userId: this.userId,
          status: 'PENDING',
          riskScore: 0,
          fraudFlags: [],
          reason: ''
        };
        this.transactions = [pendingTxn, ...this.transactions];

        // Reset form
        this.userId = '';
        this.amount = null;
        this.location = '';
      },
      error: (err) => {
        this.submitError = 'Failed to submit transaction. Please try again.';
        this.submitting = false;
        console.error('Submit error:', err);
      }
    });
  }

  private loadTransactions(): void {
    this.txnService.getAllTransactions().subscribe({
      next: (data) => {
        this.transactions = data;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }

  private connectWebSocket(): void {
    this.wsService.connect();

    this.statusSub = this.wsService.connected$.subscribe(connected => {
      this.wsConnected = connected;
    });

    this.wsSub = this.wsService.messages$.subscribe(update => {
      this.updateTransaction(update);
    });
  }

  private startPolling(): void {
    // Fallback polling every 5 seconds
    this.pollSub = interval(5000).pipe(
      switchMap(() => this.txnService.getAllTransactions())
    ).subscribe({
      next: (data) => {
        this.mergeTransactions(data);
      }
    });
  }

  private updateTransaction(update: Transaction): void {
    const index = this.transactions.findIndex(t => t.transactionId === update.transactionId);
    if (index >= 0) {
      this.transactions[index] = { ...this.transactions[index], ...update };
    } else {
      // A push can arrive before the list has ever been fetched (or for a
      // transaction submitted in another browser tab) - don't drop it.
      this.transactions = [update, ...this.transactions];
      return;
    }
    this.transactions = [...this.transactions]; // Trigger change detection
  }

  private mergeTransactions(incoming: Transaction[]): void {
    for (const txn of incoming) {
      const index = this.transactions.findIndex(t => t.transactionId === txn.transactionId);
      if (index >= 0) {
        this.transactions[index] = txn;
      } else {
        this.transactions.push(txn);
      }
    }
    this.transactions = [...this.transactions];
  }

  getStatusClass(status: string): string {
    switch (status) {
      case 'APPROVED': return 'status-approved';
      case 'REJECTED': return 'status-rejected';
      case 'PENDING': return 'status-pending';
      default: return '';
    }
  }

  getRiskLevel(score: number): string {
    if (score >= 70) return 'risk-high';
    if (score >= 40) return 'risk-medium';
    return 'risk-low';
  }

  trackByTxnId(index: number, txn: Transaction): string {
    return txn.transactionId;
  }
}
