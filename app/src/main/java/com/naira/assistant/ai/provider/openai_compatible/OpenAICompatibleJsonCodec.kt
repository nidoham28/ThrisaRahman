package com.naira.assistant.ai.provider.openai_compatible

import com.naira.assistant.ai.provider.ProviderJsonCodec
import com.naira.assistant.ai.provider.chatgpt.ChatGptJsonCodec

/** Custom and Tokens BD endpoints use the same Chat Completions JSON format. */
internal object OpenAICompatibleJsonCodec : ProviderJsonCodec by ChatGptJsonCodec
