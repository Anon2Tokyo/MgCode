package com.anon.mygocode.compact;

import com.anon.mygocode.budget.TokenUsage;
import com.anon.mygocode.llm.LLMClient;
import com.anon.mygocode.llm.LlmCallResult;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompactServiceTest {

    @Mock LLMClient llmClient;

    private CompactService service() {
        return new CompactService(llmClient);
    }

    @Test
    void shouldCompact_belowThreshold_returnsFalse() {
        List<ChatMessage> msgs = List.of(UserMessage.from("hi"));
        assertThat(service().shouldCompact(msgs)).isFalse();
    }

    @Test
    void compact_fewerThanMinMessages_doesNotCompact() {
        List<ChatMessage> msgs = new ArrayList<>();
        for (int i = 0; i < CompactService.MIN_RECENT_MESSAGES; i++) {
            msgs.add(UserMessage.from("msg " + i));
        }
        boolean result = service().compact(msgs);
        assertThat(result).isFalse();
        assertThat(msgs).hasSize(CompactService.MIN_RECENT_MESSAGES);
    }

    @Test
    void compact_moreThanMinMessages_reducesAndSummarises() {
        doAnswer(inv -> {
            Consumer<String> cb = inv.getArgument(2);
            cb.accept("summary text");
            return new LlmCallResult(
                    AiMessage.from("summary text"),
                    TokenUsage.of(10, 10),
                    10,
                    "req-1"
            );
        }).when(llmClient).streamGenerate(any(), any(), any());

        List<ChatMessage> msgs = new ArrayList<>();
        for (int i = 0; i < 10; i++) msgs.add(UserMessage.from("msg " + i));

        boolean result = service().compact(msgs);

        assertThat(result).isTrue();
        assertThat(msgs).hasSizeLessThan(10);
        assertThat(msgs.get(0)).isInstanceOf(UserMessage.class);
        // First message should contain the compaction marker
        String firstText = ((UserMessage) msgs.get(0)).singleText();
        assertThat(firstText).contains("Context compacted");
    }
}
