package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.PendingApproval;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata.ToolFeedback;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphResumeConfigFactoryTest {

    private final GraphResumeConfigFactory factory = new GraphResumeConfigFactory("approval");
    private final PendingApproval approval = new PendingApproval("t1", "leave_apply", "{\"days\":2}");

    @Test
    void pauseConfigCarriesNextNodeAndThread() {
        RunnableConfig config = factory.pauseConfig("t1", "cp-1");

        assertEquals("t1", config.threadId().orElseThrow());
        assertEquals("cp-1", config.checkPointId().orElseThrow());
        assertEquals("approval", config.nextNode().orElseThrow());
    }

    @Test
    void approveConfigHasResumeAndApprovedFeedback() {
        RunnableConfig config = factory.approveConfig("t1", "cp-1", approval);

        assertEquals("approval", config.nextNode().orElseThrow());
        assertTrue(config.metadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY).isPresent());
        Object feedback = config.metadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY).orElseThrow();
        assertTrue(feedback instanceof InterruptionMetadata);
        List<ToolFeedback> feedbacks = ((InterruptionMetadata) feedback).toolFeedbacks();
        assertEquals(1, feedbacks.size());
        assertEquals(ToolFeedback.FeedbackResult.APPROVED, feedbacks.get(0).getResult());
    }

    @Test
    void rejectConfigHasRejectedFeedback() {
        RunnableConfig config = factory.rejectConfig("t1", "cp-1", approval, "用户拒绝");

        Object feedback = config.metadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY).orElseThrow();
        List<ToolFeedback> feedbacks = ((InterruptionMetadata) feedback).toolFeedbacks();
        assertEquals(ToolFeedback.FeedbackResult.REJECTED, feedbacks.get(0).getResult());
    }

    @Test
    void rejectFeedbackCarriesReason() {
        RunnableConfig config = factory.rejectConfig("t1", "cp-1", approval, "用户拒绝");

        Object feedback = config.metadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY).orElseThrow();
        ToolFeedback toolFeedback = ((InterruptionMetadata) feedback).toolFeedbacks().get(0);
        assertEquals("用户拒绝", toolFeedback.getResponse());
        assertFalse(toolFeedback.getDescription().isBlank());
    }
}
