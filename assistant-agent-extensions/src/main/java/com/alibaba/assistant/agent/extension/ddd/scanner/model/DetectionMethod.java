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
package com.alibaba.assistant.agent.extension.ddd.scanner.model;

/**
 * DDD组件识别方式枚举。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public enum DetectionMethod {
    
    /**
     * 通过注解识别 (如 @Entity, @AggregateRoot)
     */
    ANNOTATION("注解识别"),
    
    /**
     * 通过命名约定识别 (如 *Aggregate, *Event)
     */
    NAMING_CONVENTION("命名约定"),
    
    /**
     * 通过包结构识别 (如 domain.aggregate.*)
     */
    PACKAGE_STRUCTURE("包结构"),
    
    /**
     * 通过继承关系识别 (如 extends AggregateRoot)
     */
    INHERITANCE("继承关系"),
    
    /**
     * 通过接口实现识别 (如 implements DomainEvent)
     */
    INTERFACE_IMPLEMENTATION("接口实现"),
    
    /**
     * LLM语义分析识别
     */
    LLM_SEMANTIC_ANALYSIS("LLM语义分析"),
    
    /**
     * 多种方式组合识别
     */
    COMBINED("组合识别");

    private final String description;

    DetectionMethod(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
