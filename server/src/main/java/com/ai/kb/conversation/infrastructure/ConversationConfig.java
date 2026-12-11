package com.ai.kb.conversation.infrastructure;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.conversation.application.ContextTruncator;
import com.ai.kb.conversation.application.OneShotQueryUseCase;
import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.application.TokenBudgetGuard;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.infrastructure.TokenBudgetProperties;
import com.ai.kb.retrieval.application.HybridRetrievalUseCase;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * conversation 编排装配：复用检索、模型端口，不引入新基础设施。
 */
@Configuration
public class ConversationConfig {

    @Bean
    public TokenBudgetGuard tokenBudgetGuard(TokenMeter meter, TokenBudgetProperties properties) {
        return new TokenBudgetGuard(meter, properties);
    }

    @Bean
    public ContextTruncator contextTruncator() {
        return new ContextTruncator();
    }

    @Bean
    public RagQueryUseCase ragQueryUseCase(HybridRetrievalUseCase retrieval,
                                           PromptRenderer renderer, LlmPort llmPort,
                                           PromptSpecResolver resolver, CallLogger callLogger,
                                           TokenBudgetGuard budget, ContextTruncator truncator) {
        return new RagQueryUseCase(retrieval::search, renderer, llmPort, resolver,
                callLogger, budget, truncator);
    }

    @Bean
    public OneShotQueryUseCase oneShotQueryUseCase(RagQueryUseCase rag,
                                                   AgentSessionUseCase sessions) {
        return new OneShotQueryUseCase(rag, sessions, BusinessConstants.TOOL_LEAVE_APPLY, "{\"days\":2,\"reason\":\"年假\"}");
    }
}
