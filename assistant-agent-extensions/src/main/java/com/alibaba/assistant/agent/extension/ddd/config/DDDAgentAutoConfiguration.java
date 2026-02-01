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
package com.alibaba.assistant.agent.extension.ddd.config;

import com.alibaba.assistant.agent.extension.ddd.interceptor.DDDToolContextInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * DDD Agent 自动配置
 * 
 * <p>提供 DDD 工具相关的拦截器配置
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
@Configuration
@ConditionalOnProperty(
    prefix = "spring.ai.alibaba.codeact.extension.ddd",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true
)
public class DDDAgentAutoConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(DDDAgentAutoConfiguration.class);

    /**
     * 创建 DDD 工具上下文拦截器
     * 
     * <p>该拦截器在 DDD 工具执行前，从 OverAllState 提取 project_id 等信息
     * 并注入到 ToolContext，使工具能够直接访问这些上下文信息。
     * 
     * @return DDDToolContextInterceptor 实例
     */
    @Bean
    @ConditionalOnProperty(
        prefix = "spring.ai.alibaba.codeact.extension.ddd",
        name = "tool-context-interceptor.enabled",
        havingValue = "true",
        matchIfMissing = true
    )
    public DDDToolContextInterceptor dddToolContextInterceptor() {
        logger.info("DDDAgentAutoConfiguration#dddToolContextInterceptor 创建 DDD 工具上下文拦截器");
        return new DDDToolContextInterceptor();
    }
}
