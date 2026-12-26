import type { ContentReportRecord } from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const MODERATION_COLLECTIONS = [COLLECTIONS.contentReports] as const;

export interface ModerationModuleContract {
  submitReport(
    reporterUid: string,
    storyId: string,
    reason: string,
  ): Promise<ContentReportRecord>;
  listReports(limit?: number): Promise<ReadonlyArray<ContentReportRecord>>;
  resolveReport(
    actorAdminId: string,
    reportId: string,
    status: "resolved" | "dismissed",
    resolutionNote: string,
  ): Promise<ContentReportRecord>;
}
