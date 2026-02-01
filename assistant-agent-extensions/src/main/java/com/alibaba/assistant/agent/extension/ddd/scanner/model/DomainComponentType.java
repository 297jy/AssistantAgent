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
 * DDD领域组件类型枚举。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public enum DomainComponentType {
    
    /**
     * 聚合根
     */
    AGGREGATE_ROOT("聚合根", "Aggregate Root"),
    
    /**
     * 实体
     */
    ENTITY("实体", "Entity"),
    
    /**
     * 值对象
     */
    VALUE_OBJECT("值对象", "Value Object"),
    
    /**
     * 领域服务
     */
    DOMAIN_SERVICE("领域服务", "Domain Service"),
    
    /**
     * 领域事件
     */
    DOMAIN_EVENT("领域事件", "Domain Event"),
    
    /**
     * 仓库接口
     */
    REPOSITORY("仓库接口", "Repository"),
    
    /**
     * 应用服务
     */
    APPLICATION_SERVICE("应用服务", "Application Service"),
    
    /**
     * 工厂
     */
    FACTORY("工厂", "Factory"),
    
    /**
     * 规约/规则
     */
    SPECIFICATION("规约", "Specification"),
    
    /**
     * 未知类型
     */
    UNKNOWN("未知", "Unknown");

    private final String chineseName;
    private final String englishName;

    DomainComponentType(String chineseName, String englishName) {
        this.chineseName = chineseName;
        this.englishName = englishName;
    }

    public String getChineseName() {
        return chineseName;
    }

    public String getEnglishName() {
        return englishName;
    }
}
