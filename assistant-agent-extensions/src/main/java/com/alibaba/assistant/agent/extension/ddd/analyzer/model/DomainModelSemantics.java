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
package com.alibaba.assistant.agent.extension.ddd.analyzer.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 领域模型整体语义信息。
 *
 * <p>包含项目中所有领域组件的语义信息以及组件间的关系。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainModelSemantics {

    /**
     * 项目ID
     */
    private String projectId;
    
    /**
     * 所有组件的语义信息
     */
    private List<DomainComponentSemantics> components = new ArrayList<>();
    
    /**
     * 识别出的限界上下文
     */
    private List<BoundedContextSemantics> boundedContexts = new ArrayList<>();
    
    /**
     * 组件间的关系
     */
    private List<ComponentRelationship> relationships = new ArrayList<>();
    
    /**
     * 聚合包含关系 (聚合根 -> 包含的实体/值对象列表)
     */
    private Map<String, List<String>> aggregateMembership = new HashMap<>();
    
    /**
     * 分析时间
     */
    private LocalDateTime analyzedAt;

    /**
     * 限界上下文语义信息
     */
    public static class BoundedContextSemantics {
        private String name;
        private String description;
        private List<String> aggregateRoots = new ArrayList<>();
        private List<String> domainServices = new ArrayList<>();
        private String ubiquitousLanguageTerms;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public List<String> getAggregateRoots() {
            return aggregateRoots;
        }

        public void setAggregateRoots(List<String> aggregateRoots) {
            this.aggregateRoots = aggregateRoots;
        }

        public List<String> getDomainServices() {
            return domainServices;
        }

        public void setDomainServices(List<String> domainServices) {
            this.domainServices = domainServices;
        }

        public String getUbiquitousLanguageTerms() {
            return ubiquitousLanguageTerms;
        }

        public void setUbiquitousLanguageTerms(String ubiquitousLanguageTerms) {
            this.ubiquitousLanguageTerms = ubiquitousLanguageTerms;
        }
    }

    /**
     * 组件关系
     */
    public static class ComponentRelationship {
        private String sourceComponent;
        private String targetComponent;
        private RelationshipType type;
        private String description;

        public enum RelationshipType {
            CONTAINS,           // 聚合根包含实体/值对象
            REFERENCES,         // 引用关系
            DEPENDS_ON,         // 依赖关系
            PUBLISHES,          // 发布事件
            SUBSCRIBES,         // 订阅事件
            USES,              // 使用关系
            INHERITS,          // 继承关系
            IMPLEMENTS         // 实现关系
        }

        public ComponentRelationship() {}

        public ComponentRelationship(String source, String target, RelationshipType type) {
            this.sourceComponent = source;
            this.targetComponent = target;
            this.type = type;
        }

        public String getSourceComponent() {
            return sourceComponent;
        }

        public void setSourceComponent(String sourceComponent) {
            this.sourceComponent = sourceComponent;
        }

        public String getTargetComponent() {
            return targetComponent;
        }

        public void setTargetComponent(String targetComponent) {
            this.targetComponent = targetComponent;
        }

        public RelationshipType getType() {
            return type;
        }

        public void setType(RelationshipType type) {
            this.type = type;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }
    }

    // ============ 便捷方法 ============

    /**
     * 根据类名查找组件语义
     */
    public DomainComponentSemantics findByClassName(String className) {
        return components.stream()
                .filter(c -> c.getClassName().equals(className))
                .findFirst()
                .orElse(null);
    }

    /**
     * 获取指定限界上下文的所有组件
     */
    public List<DomainComponentSemantics> getComponentsByContext(String contextName) {
        return components.stream()
                .filter(c -> contextName.equals(c.getDomainContext()))
                .toList();
    }

    /**
     * 添加组件语义
     */
    public void addComponent(DomainComponentSemantics component) {
        components.add(component);
    }

    /**
     * 添加关系
     */
    public void addRelationship(ComponentRelationship relationship) {
        relationships.add(relationship);
    }

    // ============ Getters and Setters ============

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public List<DomainComponentSemantics> getComponents() {
        return components;
    }

    public void setComponents(List<DomainComponentSemantics> components) {
        this.components = components;
    }

    public List<BoundedContextSemantics> getBoundedContexts() {
        return boundedContexts;
    }

    public void setBoundedContexts(List<BoundedContextSemantics> boundedContexts) {
        this.boundedContexts = boundedContexts;
    }

    public List<ComponentRelationship> getRelationships() {
        return relationships;
    }

    public void setRelationships(List<ComponentRelationship> relationships) {
        this.relationships = relationships;
    }

    public Map<String, List<String>> getAggregateMembership() {
        return aggregateMembership;
    }

    public void setAggregateMembership(Map<String, List<String>> aggregateMembership) {
        this.aggregateMembership = aggregateMembership;
    }

    public LocalDateTime getAnalyzedAt() {
        return analyzedAt;
    }

    public void setAnalyzedAt(LocalDateTime analyzedAt) {
        this.analyzedAt = analyzedAt;
    }
}
