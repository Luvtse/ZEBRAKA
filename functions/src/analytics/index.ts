import type { AnalyticsEventRecord } from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const ANALYTICS_COLLECTIONS = [
  COLLECTIONS.analyticsEvents,
  COLLECTIONS.generationRecords,
  COLLECTIONS.referralCodes,
  COLLECTIONS.referralEvents,
] as const;

export interface AnalyticsModuleContract {
  recordEvent(event: Omit<AnalyticsEventRecord, "eventId" | "createdAt">): Promise<void>;
}
