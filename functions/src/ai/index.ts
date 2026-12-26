import type {
  ChoiceAction,
  GenerationRecord,
  PromptVersionRecord,
  StorySceneContract,
  SupportedLanguage,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const AI_COLLECTIONS = [
  COLLECTIONS.generationRecords,
  COLLECTIONS.promptVersions,
] as const;

export interface AiScenePromptInput {
  readonly dreamText: string;
  readonly outputLanguage: SupportedLanguage;
  readonly sceneNumber: number;
  readonly maxScenes: number;
  readonly previousSceneTitle?: string;
  readonly selectedChoiceText?: string;
  readonly selectedAction?: ChoiceAction;
}

export interface AiOrchestrationModuleContract {
  generateScene(input: AiScenePromptInput): Promise<{
    readonly scene: StorySceneContract;
    readonly usage: Pick<
      GenerationRecord,
      "modelName" | "promptVersionId" | "inputTokens" | "outputTokens" | "retries" | "durationMs" | "estimatedCostUsd"
    >;
  }>;
  getApprovedPrompt(language: SupportedLanguage): Promise<PromptVersionRecord | null>;
}
