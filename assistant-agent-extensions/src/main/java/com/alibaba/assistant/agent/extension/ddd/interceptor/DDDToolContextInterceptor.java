/*
 * Copyright 2024-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.assistant.agent.extension.ddd.interceptor;

import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallHandler;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallRequest;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolCallResponse;
import com.alibaba.cloud.ai.graph.agent.interceptor.ToolInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DDD 工具上下文拦截器（占位符实现）
 * 
 * <p>此拦截器当前仅用于日志记录。DDD 工具会直接从 ToolContext 中的 OverAllState 读取 project_id。
 * 
 * <p>使用场景：当 DDD 工具由 LLM 直接调用时，工具可以从 ToolContext 访问 OverAllState 中的数据。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DDDToolContextInterceptor extends ToolInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(DDDToolContextInterceptor.class);

    @Override
    public ToolCallResponse interceptToolCall(ToolCallRequest request, ToolCallHandler handler) {
        logger.debug("DDDToolContextInterceptor#interceptToolCall - 工具调用: toolName={}", 
            request.getToolName());

        // 直接传递给处理器
        // DDD 工具会从 ToolContext 的 OverAllState 中读取 project_id
        return handler.call(request);
    }

    @Override
    public String getName() {
        return "DDDToolContextInterceptor";
    }
}
