package com.ios27phone.fabric;

import java.nio.file.*;

/** Exercise the standalone installer against disposable files. */
public final class UpdateInstallerSmokeTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("phone-update-test-");
        Path target=dir.resolve("phone.jar"), staged=dir.resolve("phone.pending"), added=dir.resolve("extra.jar");
        try {
            Files.writeString(target,"old"); Files.writeString(staged,"new");
            String old=UpdateInstaller.sha256(target), next=UpdateInstaller.sha256(staged);
            String deadPid="2147483647";
            UpdateInstaller.main(new String[]{deadPid,staged.toString(),target.toString(),next,"wrong"});
            if (!Files.readString(target).equals("old")) throw new AssertionError("Changed on invalid hash");
            UpdateInstaller.main(new String[]{deadPid,staged.toString(),target.toString(),next,old});
            if (!Files.readString(target).equals("new")) throw new AssertionError("Replacement failed");
            Files.writeString(staged,"extra");
            UpdateInstaller.main(new String[]{"--add",deadPid,staged.toString(),added.toString(),UpdateInstaller.sha256(staged)});
            if (!Files.readString(added).equals("extra")) throw new AssertionError("Add failed");
            System.out.println("Updater replacement and add checks passed");
        } finally {
            Files.deleteIfExists(staged); Files.deleteIfExists(target); Files.deleteIfExists(added); Files.deleteIfExists(dir);
        }
    }
}
