package com.ios27phone.fabric;

import java.nio.file.*;
import java.security.MessageDigest;
import java.io.InputStream;
import java.util.HexFormat;

/** Standalone helper. Runs after the game exits so Windows can release the mod JAR. */
public final class UpdateInstaller {
    public static String sha256(Path path) throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try (InputStream in=Files.newInputStream(path)) { byte[] b=new byte[65536]; int n; while ((n=in.read(b))!=-1) digest.update(b,0,n); }
        return HexFormat.of().formatHex(digest.digest());
    }
    public static void main(String[] args) throws Exception {
        if (args.length==5 && args[0].equals("--add")) {
            long pid=Long.parseLong(args[1]); Path staged=Path.of(args[2]), target=Path.of(args[3]);
            if (!target.isAbsolute() || !target.toString().endsWith(".jar") || !staged.toString().endsWith(".pending")) return;
            ProcessHandle.of(pid).ifPresent(p->p.onExit().join());
            if (!Files.isRegularFile(staged) || Files.exists(target) || !sha256(staged).equals(args[4])) return;
            Files.createDirectories(target.getParent());
            Files.copy(staged,target); Files.deleteIfExists(staged); return;
        }
        if (args.length!=5) return;
        long pid=Long.parseLong(args[0]); Path staged=Path.of(args[1]), target=Path.of(args[2]);
        if (!target.isAbsolute() || !target.toString().endsWith(".jar") || !staged.toString().endsWith(".pending")) return;
        ProcessHandle.of(pid).ifPresent(p->p.onExit().join());
        if (!Files.isRegularFile(staged) || !Files.isRegularFile(target) || !sha256(staged).equals(args[3]) || !sha256(target).equals(args[4])) return;
        Path replacement=Files.createTempFile(target.getParent(),".ios27phone-",".tmp");
        Files.copy(staged,replacement,StandardCopyOption.REPLACE_EXISTING);
        try { Files.move(replacement,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(replacement,target,StandardCopyOption.REPLACE_EXISTING); }
        Files.deleteIfExists(staged);
    }
}
