import type {
  AuthorizeGenerationRequest,
  AuthorizeGenerationResponse,
  EntitlementConfig,
  PlanTier,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const ENTITLEMENTS_COLLECTIONS = [
  COLLECTIONS.entitlements,
  COLLECTIONS.subscriptions,
  COLLECTIONS.systemSettings,
] as const;

export interface EntitlementsModuleContract {
  getConfigForTier(planTier: PlanTier): Promise<EntitlementConfig>;
  getMyEntitlements(uid: string): Promise<AuthorizeGenerationResponse>;
  authorizeGeneration(
    uid: string,
    request: AuthorizeGenerationRequest,
  ): Promise<AuthorizeGenerationResponse>;
}

export * from "./engine";
