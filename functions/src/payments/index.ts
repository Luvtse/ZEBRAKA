import type {
  CreatePaymentOrderRequest,
  InitializeCheckoutResponse,
  PaymentOrderRecord,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export {
  CHAPA_DEFAULT_ENABLED_METHODS,
  ChapaPaymentAdapter,
  formatMinorUnitsForChapa,
  parseChapaAmountToMinor,
  resolveChapaConfig,
  verifyChapaWebhookSignature,
  type ChapaConfig,
  type ChapaInitializeRequest,
  type ChapaInitializeResult,
  type ChapaMode,
  type ChapaResult,
  type ChapaVerifyResult,
} from "./chapaAdapter";

export {
  PaymentOrchestrationEngine,
  type ExtendedPaymentOrderRecord,
  type PaymentCustomerInfo,
  type PaymentEngineResult,
  type PaymentStoreAdapter,
  type PaymentTransactionAuditRecord,
  type PaymentTransactionContext,
  type PaymentWebhookEventRecord,
  type SubscriptionGrantRecord,
} from "./engine";

export const PAYMENTS_COLLECTIONS = [
  COLLECTIONS.paymentOrders,
  COLLECTIONS.paymentTransactions,
  COLLECTIONS.paymentWebhookEvents,
] as const;

export interface PaymentsModuleContract {
  createPaymentOrder(
    uid: string,
    request: CreatePaymentOrderRequest,
  ): Promise<PaymentOrderRecord>;
  initializeCheckout(uid: string, orderId: string): Promise<InitializeCheckoutResponse>;
  verifyPayment(orderId: string): Promise<PaymentOrderRecord>;
  handleWebhook(
    providerSignature: string,
    rawBody: string,
  ): Promise<{ readonly processed: boolean; readonly idempotentDuplicate: boolean }>;
  getMyPaymentHistory(uid: string, limit?: number): Promise<ReadonlyArray<PaymentOrderRecord>>;
}
