package org.jdownloader.captcha.v2.solver.lmstudio;

import java.io.IOException;

import org.appwork.testframework.AWTest;

public class LMStudioSolverTest extends AWTest {
    public static void main(final String[] args) {
        AWTest.run();
    }

    @Override
    public void runTest() throws Exception {
        assertEquals("KoYy2j", LMStudioSolver.parseAnswer("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\" KoYy2j\\n\"}}]}"));
        assertRejected("{}");
        assertRejected("{\"choices\":[]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"abc\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"I cannot read this image\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"```abc```\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"\"}}]}");
    }

    private void assertRejected(final String json) throws Exception {
        boolean rejected = false;
        try {
            LMStudioSolver.parseAnswer(json);
        } catch (IOException expected) {
            rejected = true;
        }
        assertTrue(rejected, "Response must be rejected: " + json);
    }
}
