package com.ai.kb.agent.interfaces;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.agent.application.ReActCallResult;
import com.ai.kb.agent.domain.AgentCheckpoint;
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

    public AgentController(AgentSessionUseCase sessions) {
        this.sessions = sessions;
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
}
