package com.ai.kb.chat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/llm")
public class LLMChatController {

    @Autowired
    private LlmClient llmClient;

    @GetMapping("/chat")
    public String chat(@RequestParam String question) {
        System.out.println(llmClient.provider());
        String response = llmClient.chat(question);
        System.out.println("response: "+response);
        return response;
    }

}
