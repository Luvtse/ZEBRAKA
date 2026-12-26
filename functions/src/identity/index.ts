import type {
  BootstrapUserRequest,
  UpdateProfileRequest,
  UserRecord,
  UserSettingsRecord,
} from "@zebraka/contracts";
import { COLLECTIONS } from "../shared/collections";

export const IDENTITY_COLLECTIONS = [
  COLLECTIONS.users,
  COLLECTIONS.userSettings,
] as const;

export interface IdentityModuleContract {
  bootstrapUser(uid: string, request: BootstrapUserRequest): Promise<UserRecord>;
  getMyProfile(uid: string): Promise<UserRecord | null>;
  updateMyProfile(uid: string, request: UpdateProfileRequest): Promise<UserRecord>;
  getMySettings(uid: string): Promise<UserSettingsRecord | null>;
  deleteMyAccount(uid: string): Promise<{ readonly deleted: boolean }>;
}
