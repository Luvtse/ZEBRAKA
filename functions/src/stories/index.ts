import type {
  CreateStoryRequest,
  CreateStoryResponse,
  GenerateNextSceneRequest,
  GenerateNextSceneResponse,
  StoryRecord,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const STORIES_COLLECTIONS = [
  COLLECTIONS.dreams,
  COLLECTIONS.stories,
  COLLECTIONS.scenesSubcollection,
] as const;

export interface StoriesModuleContract {
  createStory(uid: string, request: CreateStoryRequest): Promise<CreateStoryResponse>;
  generateNextScene(
    uid: string,
    request: GenerateNextSceneRequest,
  ): Promise<GenerateNextSceneResponse>;
  completeStory(uid: string, storyId: string): Promise<StoryRecord>;
  getStory(uid: string, storyId: string): Promise<StoryRecord | null>;
  listMyStories(uid: string, limit?: number): Promise<ReadonlyArray<StoryRecord>>;
  deleteStory(uid: string, storyId: string): Promise<{ readonly deleted: boolean }>;
}
