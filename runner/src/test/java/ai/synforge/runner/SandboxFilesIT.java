package ai.synforge.runner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import ai.synforge.runner.ExecService.ExecResult;
import ai.synforge.runner.ExecService.Stack;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.unit.DataSize;

/** Upload and diff with real containers, so it needs Docker. */
@Timeout(120)
@Execution(ExecutionMode.CONCURRENT)
class SandboxFilesIT {

    private final ExecService service = service();

    @BeforeAll
    @Timeout(600)
    static void buildImage() throws Exception {
        Process build = new ProcessBuilder(
                "docker", "build", "-q", "-t", Stack.NODE.image(), "images/node").redirectErrorStream(true).start();
        String output = new String(build.getInputStream().readAllBytes());
        assertThat(build.waitFor()).as(output).isZero();
    }

    @AfterEach
    void cleanUp() {
        service.destroyAll();
    }

    @Test
    void unpacksTheFilesAndHasNoChangesAtFirst() {
        UUID id = upload(Map.of("src/app.js", "a\n", "with space.txt", "b\n"));

        assertThat(run(id, "cat src/app.js 'with space.txt'; ls -A").output().text())
                .isEqualTo("a\nb\nsrc\nwith space.txt\n");
        assertThat(service.diff(id)).isEmpty();
    }

    /** The real purpose: the patch turns the uploaded files into exactly the changed files. */
    @Test
    void patchRecreatesTheChangesExactly() {
        Map<String, String> files = Map.of(
                "edit.txt", "one\ntwo\n", "delete.txt", "x\n", "move.txt", "same\n", "crlf.txt", "a\r\nb\r\n",
                ".gitattributes", "* text=auto eol=lf\n*.txt diff=custom\n");
        UUID changed = upload(files);
        String change = "echo three >> edit.txt; rm delete.txt; mkdir d; mv move.txt d/moved.txt; "
                + "printf 'a\\r\\nc\\r\\n' > crlf.txt; printf '\\0\\1\\377' > binary; printf 'caf\\351\\n' > latin1; "
                + "echo '#!/bin/sh' > run.sh; chmod +x run.sh; ln -s edit.txt link; printf 'no newline' > 'ü x'";
        assertThat(run(changed, change).exitCode()).isZero();

        byte[] patch = service.diff(changed);

        UUID fresh = upload(files);
        assertThat(run(fresh, "echo " + Base64.getEncoder().encodeToString(patch)
                + " | base64 -d > /tmp/p && git apply /tmp/p").output().text()).isEmpty();
        String list = "find . -printf '%P %y %m %l\\n' | sort; find . -type f | sort | xargs -d '\\n' sha256sum";
        assertThat(run(fresh, list).output().text()).isEqualTo(run(changed, list).output().text());
        // Both paths of a moved file are visible to path rules.
        assertThat(new String(patch, StandardCharsets.UTF_8))
                .contains("--- a/move.txt", "+++ b/d/moved.txt").doesNotContain("rename from");
    }

    @Test
    void leavesOutNewIgnoredFilesButNotUploadedOnes() {
        UUID id = upload(Map.of(".gitignore", "node_modules/\n*.log\n", "kept.log", "a\n"));
        run(id, "mkdir node_modules; echo x > node_modules/x.js; echo x > new.log; echo b > kept.log");

        assertThat(diff(id)).contains("b/kept.log").doesNotContain("node_modules", "new.log");
    }

    @Test
    void diffCanBeRepeatedAndIgnoresGitUseInTheWorkspace() {
        UUID id = upload(Map.of("a.txt", "a\n"));
        run(id, "git init -q; git add -A; git -c user.name=x -c user.email=x@x commit -qm x; echo b > a.txt; "
                + "git config --global diff.noprefix true");

        String first = diff(id);

        assertThat(first).contains("--- a/a.txt", "-a\n+b\n").doesNotContain(".git/");
        assertThat(diff(id)).isEqualTo(first);
    }

    @Test
    void refusesADiffThatWouldBeIncomplete() {
        UUID large = upload(Map.of("a.txt", "a\n"));
        run(large, "head -c 200000 /dev/zero | tr '\\0' x > big.txt");
        assertThatExceptionOfType(DiffException.class).isThrownBy(() -> service.diff(large))
                .withMessageContaining("larger");

        UUID embedded = upload(Map.of("a.txt", "a\n"));
        run(embedded, "mkdir sub; cd sub; git init -q; echo x > x; git add x; "
                + "git -c user.name=x -c user.email=x@x commit -qm x");
        assertThatExceptionOfType(DiffException.class).isThrownBy(() -> service.diff(embedded))
                .withMessageContaining("repository of its own");

        UUID damaged = upload(Map.of("a.txt", "a\n"));
        run(damaged, "rm -rf ~/.synforge-base; echo b > a.txt");
        assertThatExceptionOfType(DiffException.class).isThrownBy(() -> service.diff(damaged));
    }

    @Test
    void refusesADamagedArchiveAndDestroysTheSandbox() {
        byte[] good = archive(Map.of("a.txt", "a\n".repeat(10_000)));
        for (byte[] bad : new byte[][] {
                "not an archive".getBytes(StandardCharsets.UTF_8), new byte[0], Arrays.copyOf(good, good.length / 2)}) {
            UUID id = service.create(Stack.NODE);

            assertThatIllegalArgumentException().isThrownBy(
                    () -> service.upload(id, new ByteArrayInputStream(bad)));
            assertThatExceptionOfType(SandboxException.class).isThrownBy(() -> run(id, "true"));
        }
    }

    /** A small archive that unpacks to more than the disk limit. */
    @Test
    void refusesAnArchiveThatDoesNotFit() {
        UUID id = service.create(Stack.NODE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.upload(id, stream(Map.of("big", "x".repeat(40_000_000)))))
                .withMessageContaining("could not be unpacked: tar: big");
    }

    @Test
    void refusesAnArchiveOverTheUploadLimit() {
        UUID id = service.create(Stack.NODE);

        byte[] random = new byte[3_000_000];
        new Random(1).nextBytes(random);
        String hardToCompress = Base64.getEncoder().encodeToString(random);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.upload(id, stream(Map.of("a", hardToCompress))))
                .withMessageContaining("larger than");
    }

    @Test
    void doesNotUnpackOutsideTheWorkspace() {
        UUID id = service.create(Stack.NODE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.upload(id, stream(Map.of("../tmp/escaped", "x"))));
    }

    @Test
    void needsExactlyOneUpload() {
        UUID id = service.create(Stack.NODE);
        assertThatIllegalStateException().isThrownBy(() -> service.diff(id));
        service.upload(id, stream(Map.of()));
        run(id, "echo a > a.txt");

        assertThat(diff(id)).contains("new file mode 100644");
    }

    @Test
    void refusesASecondUploadAndKeepsTheFiles() {
        UUID id = upload(Map.of("a.txt", "a\n"));

        assertThatIllegalStateException().isThrownBy(() -> service.upload(id, stream(Map.of("a.txt", "b\n"))));
        assertThat(run(id, "cat a.txt").output().text()).isEqualTo("a\n");
    }

    private UUID upload(Map<String, String> files) {
        UUID id = service.create(Stack.NODE);
        service.upload(id, stream(files));
        return id;
    }

    private String diff(UUID id) {
        return new String(service.diff(id), StandardCharsets.UTF_8);
    }

    private ExecResult run(UUID id, String command) {
        return service.exec(id, command, Duration.ofSeconds(30));
    }

    private static InputStream stream(Map<String, String> files) {
        return new ByteArrayInputStream(archive(files));
    }

    /** A minimal ustar writer, so that the runner needs no archive library and tests can use hostile names. */
    static byte[] archive(Map<String, String> files) {
        var bytes = new ByteArrayOutputStream();
        try (var out = new GZIPOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                byte[] content = file.getValue().getBytes(StandardCharsets.UTF_8);
                byte[] header = new byte[512];
                put(header, 0, file.getKey());
                put(header, 100, "0000644");
                put(header, 108, "0000000");
                put(header, 116, "0000000");
                put(header, 124, String.format("%011o", content.length));
                put(header, 136, "00000000000");
                put(header, 148, "        ");
                put(header, 156, "0");
                put(header, 257, "ustar\u000000");
                int sum = 0;
                for (byte b : header) {
                    sum += b & 0xFF;
                }
                put(header, 148, String.format("%06o\0 ", sum));
                out.write(header);
                out.write(content);
                out.write(new byte[(512 - content.length % 512) % 512]);
            }
            out.write(new byte[1024]);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void put(byte[] header, int offset, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(bytes, 0, header, offset, bytes.length);
    }

    private static ExecService service() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("local");
        var disk = DataSize.ofMegabytes(32);
        return new ExecService(new SandboxRuntime("runc", environment), new SandboxLimits(1,
                DataSize.ofMegabytes(512), 64, disk, disk, disk, DataSize.ofBytes(10_000),
                DataSize.ofKilobytes(100), DataSize.ofMegabytes(1), 100, Duration.ofMinutes(1), Duration.ofMinutes(5)));
    }
}
