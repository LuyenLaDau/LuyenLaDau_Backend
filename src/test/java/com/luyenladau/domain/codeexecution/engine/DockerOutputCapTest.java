package com.luyenladau.domain.codeexecution.engine;
import com.luyenladau.domain.codeexecution.config.DockerExecutionConfig;
import com.github.dockerjava.api.DockerClient;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DockerOutputCapTest {
    @Test void multibyteOutputStaysWithinByteBudgetWithoutBrokenCharacters() {
        var config=new DockerExecutionConfig(); config.setMaxOutputBytes(5);
        var engine=new DockerExecutionEngine(mock(DockerClient.class),config);
        String result=engine.truncateOutput("đậu🙂abc");
        assertTrue(result.getBytes(StandardCharsets.UTF_8).length<=5);
        assertFalse(result.contains("\uFFFD"));
        assertEquals("đậ",result);
    }
    @Test void exactByteBoundaryAndEmptyOutputArePreserved() {
        var config=new DockerExecutionConfig(); config.setMaxOutputBytes(4);
        var engine=new DockerExecutionEngine(mock(DockerClient.class),config);
        assertEquals("🙂",engine.truncateOutput("🙂x"));
        assertEquals("abcd",engine.truncateOutput("abcd"));
        assertEquals("",engine.truncateOutput(null));
    }
}
