import type {
  CreditTransactionRecord,
  WalletRecord,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const WALLET_COLLECTIONS = [
  COLLECTIONS.creditWallets,
  COLLECTIONS.creditTransactions,
] as const;

export interface WalletModuleContract {
  getMyWallet(uid: string): Promise<WalletRecord>;
  listMyTransactions(uid: string, limit?: number): Promise<ReadonlyArray<CreditTransactionRecord>>;
  reserveCredits(
    uid: string,
    amount: number,
    referenceId: string,
    idempotencyKey: string,
  ): Promise<CreditTransactionRecord>;
  commitReservation(
    reservationId: string,
    idempotencyKey: string,
  ): Promise<CreditTransactionRecord>;
  releaseReservation(
    reservationId: string,
    reason: string,
    idempotencyKey: string,
  ): Promise<CreditTransactionRecord>;
}

export * from "./engine";
