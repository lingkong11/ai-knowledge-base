package com.ai.kb.agent.interfaces;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.agent.application.ApprovalUseCase;
import com.ai.kb.agent.application.ReActCallResult;
import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.PendingApproval;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentSessionUseCase sessions;
    private final ApprovalUseCase approvals;

    public AgentController(AgentSessionUseCase sessions, ApprovalUseCase approvals) {
        this.sessions = sessions;
        this.approvals = approvals;
    }

    @PostMapping("/call")
    public ReActCallResult call(@RequestBody AgentCallRequest request) {
        return sessions.call(request.threadId(), request.tool(), request.argsJson());
    }

    @GetMapping("/checkpoint/{threadId}")
    public ResponseEntity<AgentCheckpoint> checkpoint(@PathVariable String threadId) {
        Optional<AgentCheckpoint> found = sessions.recover(threadId);
        return found.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/pending/{threadId}")
    public ResponseEntity<PendingApproval> pending(@PathVariable String threadId) {
        return approvals.pending(threadId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/approve")
    public ResponseEntity<ReActCallResult> approve(@RequestBody AgentApproveRequest request) {
        if (request.action() == null) {
            return ResponseEntity.badRequest().build();
        }
        try {
            ReActCallResult result = switch (request.action()) {
                case "approve" -> approvals.approve(request.threadId());
                case "reject" -> approvals.reject(request.threadId());
                default -> throw new IllegalArgumentException("未知审批动作: " + request.action());
            };
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            String message = e.getMessage();
            if (message != null && (message.startsWith("无待审批项") || message.startsWith("threadId"))) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.badRequest().build();
        }
    }
}
