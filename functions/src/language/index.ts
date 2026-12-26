import type { SupportedLanguage } from "@zebraka/contracts";

export interface LanguageResolution {
  readonly detectedInputLanguage: SupportedLanguage;
  readonly selectedOutputLanguage: SupportedLanguage;
}

export interface LanguageModuleContract {
  detectLanguage(text: string): SupportedLanguage;
  resolveStoryLanguages(
    dreamText: string,
    outputOverride?: SupportedLanguage | null,
  ): LanguageResolution;
  isSupported(code: string): code is SupportedLanguage;
}
