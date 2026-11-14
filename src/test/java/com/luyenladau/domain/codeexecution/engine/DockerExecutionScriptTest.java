package com.luyenladau.domain.codeexecution.engine;

import com.github.dockerjava.api.DockerClient;
import com.luyenladau.common.enums.SupportedLanguage;
import com.luyenladau.domain.codeexecution.config.DockerExecutionConfig;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

class DockerExecutionScriptTest {
    @TempDir Path directory;

    @ParameterizedTest
    @EnumSource(value = SupportedLanguage.class, names = {"JAVA", "CPP"})
    void compiledProgramReceivesExactStdinAndUserTextCannotEscapeIntoShell(SupportedLanguage language) throws Exception {
        String shell = Files.isExecutable(Path.of("/bin/sh")) ? "/bin/sh" : "C:/Program Files/Git/bin/bash.exe";
        assumeTrue(Files.isExecutable(Path.of(shell)), "Requires a POSIX shell (Git Bash on Windows)");
        DockerExecutionConfig config = new DockerExecutionConfig();
        config.setWorkspaceDir(directory.toString().replace('\\', '/'));
        DockerExecutionEngine engine = new DockerExecutionEngine(mock(DockerClient.class), config);
        String source = "LUYENLADAU_EOF\nprintf 'INJECTED'\n$(printf injected)\n";
        String input = "  tiếng Việt  \nLUYENLADAU_STDIN_EOF\n$(printf injected)";

        // Stub compilation and make the resulting program echo stdin. This executes
        // the generated shell script without needing installed Java/C++ compilers.
        String stubs = "javac() { :; }\njava() { cat; }\n";
        // POSIX sh does not allow '+' in function names, so stub g++ via PATH.
        Path compilerStub = directory.resolve("g++");
        Files.writeString(compilerStub, "#!/bin/sh\n"
                + "while [ \"$1\" != '-o' ]; do shift; done\n"
                + "shift\n"
                + "printf '#!/bin/sh\\ncat\\n' > \"$1\"\n"
                + "chmod +x \"$1\"\n", StandardCharsets.UTF_8);
        assertThat(compilerStub.toFile().setExecutable(true)).isTrue();
        Path script = directory.resolve("run.sh");
        Files.writeString(script, stubs + engine.buildExecutionScript(language, source, input), StandardCharsets.UTF_8);
        ProcessBuilder builder = new ProcessBuilder(shell, script.toString().replace('\\', '/'));
        builder.environment().put("PATH", directory + java.io.File.pathSeparator + builder.environment().get("PATH"));
        Process process = builder.start();
        process.getOutputStream().close();
        assertThat(process.waitFor(10, TimeUnit.SECONDS)).isTrue();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.exitValue()).as(stderr).isZero();
        assertThat(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isEqualTo(input);
        assertThat(Files.readString(directory.resolve(language == SupportedLanguage.JAVA ? "Main.java" : "solution.cpp")))
                .isEqualTo(source);
    }
}
