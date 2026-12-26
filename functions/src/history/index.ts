import type { StoryRecord } from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const HISTORY_COLLECTIONS = [
  COLLECTIONS.dreams,
  COLLECTIONS.stories,
  COLLECTIONS.scenesSubcollection,
] as const;

export interface HistoryModuleContract {
  listUserStories(uid: string, limit?: number): Promise<ReadonlyArray<StoryRecord>>;
  deleteUserStory(uid: string, storyId: string): Promise<{ readonly deleted: boolean }>;
}
