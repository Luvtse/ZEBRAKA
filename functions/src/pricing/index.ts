import type {
  PricingPackageRecord,
  SupportedCurrency,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export {
  DEFAULT_PRICING_EXPERIMENT_CATALOG,
  PricingService,
  type LockedPricingSnapshot,
  type PricingFlags,
  type PricingStoreAdapter,
} from "./catalog";

export const PRICING_COLLECTIONS = [COLLECTIONS.pricingPackages] as const;

export interface PricingModuleContract {
  listActivePackages(currency: SupportedCurrency): Promise<ReadonlyArray<PricingPackageRecord>>;
  getPackageSnapshot(packageId: string): Promise<PricingPackageRecord | null>;
}
