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

import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 领域组件语义信息。
 *
 * <p>包含LLM分析出的业务语义，用于向量化存储和检索。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainComponentSemantics {

    /**
     * 组件唯一标识
     */
    private String componentId;
    
    /**
     * 类名
     */
    private String className;
    
    /**
     * 全限定名
     */
    private String fullyQualifiedName;
    
    /**
     * 包名
     */
    private String packageName;
    
    /**
     * 组件类型
     */
    private DomainComponentType type;
    
    /**
     * 项目ID
     */
    private String projectId;
    
    /**
     * 文件路径
     */
    private String filePath;
    
    // ============ LLM分析出的语义信息 ============
    
    /**
     * 业务含义描述
     */
    private String businessDescription;
    
    /**
     * 所属限界上下文
     */
    private String domainContext;
    
    /**
     * 核心职责列表
     */
    private List<String> responsibilities = new ArrayList<>();
    
    /**
     * 业务规则列表
     */
    private List<String> businessRules = new ArrayList<>();
    
    /**
     * 不变量列表
     */
    private List<String> invariants = new ArrayList<>();
    
    /**
     * 相关概念列表
     */
    private List<RelatedConcept> relatedConcepts = new ArrayList<>();
    
    /**
     * 关键业务方法
     */
    private List<BusinessMethod> keyMethods = new ArrayList<>();
    
    /**
     * 使用的注解
     */
    private List<String> annotations = new ArrayList<>();
    
    // ============ Embedding相关 ============
    
    /**
     * 用于Embedding的综合文本
     */
    private String embeddingText;
    
    /**
     * Embedding向量
     */
    private float[] embeddingVector;
    
    /**
     * 源码哈希（用于检测变更）
     */
    private String sourceCodeHash;
    
    /**
     * 分析时间
     */
    private LocalDateTime analyzedAt;
    
    /**
     * 分析模型
     */
    private String analyzedBy;

    // ============ 内部类 ============

    /**
     * 相关概念
     */
    public static class RelatedConcept {
        private String name;
        private String relationship;
        private String description;

        public RelatedConcept() {}

        public RelatedConcept(String name, String relationship) {
            this.name = name;
            this.relationship = relationship;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getRelationship() {
            return relationship;
        }

        public void setRelationship(String relationship) {
            this.relationship = relationship;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }
    }

    /**
     * 业务方法
     */
    public static class BusinessMethod {
        private String name;
        private String description;
        private String businessBehavior;

        public BusinessMethod() {}

        public BusinessMethod(String name, String description) {
            this.name = name;
            this.description = description;
        }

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

        public String getBusinessBehavior() {
            return businessBehavior;
        }

        public void setBusinessBehavior(String businessBehavior) {
            this.businessBehavior = businessBehavior;
        }
    }

    // ============ Builder ============

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final DomainComponentSemantics instance = new DomainComponentSemantics();

        public Builder componentId(String componentId) {
            instance.componentId = componentId;
            return this;
        }

        public Builder className(String className) {
            instance.className = className;
            return this;
        }

        public Builder fullyQualifiedName(String fullyQualifiedName) {
            instance.fullyQualifiedName = fullyQualifiedName;
            return this;
        }

        public Builder packageName(String packageName) {
            instance.packageName = packageName;
            return this;
        }

        public Builder type(DomainComponentType type) {
            instance.type = type;
            return this;
        }

        public Builder projectId(String projectId) {
            instance.projectId = projectId;
            return this;
        }

        public Builder filePath(String filePath) {
            instance.filePath = filePath;
            return this;
        }

        public Builder businessDescription(String businessDescription) {
            instance.businessDescription = businessDescription;
            return this;
        }

        public Builder domainContext(String domainContext) {
            instance.domainContext = domainContext;
            return this;
        }

        public Builder responsibilities(List<String> responsibilities) {
            instance.responsibilities = responsibilities != null ? responsibilities : new ArrayList<>();
            return this;
        }

        public Builder businessRules(List<String> businessRules) {
            instance.businessRules = businessRules != null ? businessRules : new ArrayList<>();
            return this;
        }

        public Builder invariants(List<String> invariants) {
            instance.invariants = invariants != null ? invariants : new ArrayList<>();
            return this;
        }

        public Builder relatedConcepts(List<RelatedConcept> relatedConcepts) {
            instance.relatedConcepts = relatedConcepts != null ? relatedConcepts : new ArrayList<>();
            return this;
        }

        public Builder keyMethods(List<BusinessMethod> keyMethods) {
            instance.keyMethods = keyMethods != null ? keyMethods : new ArrayList<>();
            return this;
        }

        public Builder annotations(List<String> annotations) {
            instance.annotations = annotations != null ? annotations : new ArrayList<>();
            return this;
        }

        public Builder embeddingText(String embeddingText) {
            instance.embeddingText = embeddingText;
            return this;
        }

        public Builder embeddingVector(float[] embeddingVector) {
            instance.embeddingVector = embeddingVector;
            return this;
        }

        public Builder sourceCodeHash(String sourceCodeHash) {
            instance.sourceCodeHash = sourceCodeHash;
            return this;
        }

        public Builder analyzedAt(LocalDateTime analyzedAt) {
            instance.analyzedAt = analyzedAt;
            return this;
        }

        public Builder analyzedBy(String analyzedBy) {
            instance.analyzedBy = analyzedBy;
            return this;
        }

        public DomainComponentSemantics build() {
            if (instance.analyzedAt == null) {
                instance.analyzedAt = LocalDateTime.now();
            }
            return instance;
        }
    }

    // ============ 便捷方法 ============

    /**
     * 生成用于Embedding的文本
     */
    public String generateEmbeddingText() {
        StringBuilder sb = new StringBuilder();
        sb.append("类型: ").append(type != null ? type.getChineseName() : "未知").append("\n");
        sb.append("类名: ").append(className).append("\n");
        sb.append("限界上下文: ").append(domainContext != null ? domainContext : "未知").append("\n");
        sb.append("业务含义: ").append(businessDescription != null ? businessDescription : "无").append("\n");
        
        if (!responsibilities.isEmpty()) {
            sb.append("核心职责: ").append(String.join("; ", responsibilities)).append("\n");
        }
        
        if (!businessRules.isEmpty()) {
            sb.append("业务规则: ").append(String.join("; ", businessRules)).append("\n");
        }
        
        if (!invariants.isEmpty()) {
            sb.append("不变量: ").append(String.join("; ", invariants)).append("\n");
        }
        
        if (!relatedConcepts.isEmpty()) {
            List<String> relations = relatedConcepts.stream()
                    .map(rc -> rc.getName() + "(" + rc.getRelationship() + ")")
                    .toList();
            sb.append("相关概念: ").append(String.join(", ", relations)).append("\n");
        }
        
        this.embeddingText = sb.toString();
        return this.embeddingText;
    }

    // ============ Getters and Setters ============

    public String getComponentId() {
        return componentId;
    }

    public void setComponentId(String componentId) {
        this.componentId = componentId;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getFullyQualifiedName() {
        return fullyQualifiedName;
    }

    public void setFullyQualifiedName(String fullyQualifiedName) {
        this.fullyQualifiedName = fullyQualifiedName;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public DomainComponentType getType() {
        return type;
    }

    public void setType(DomainComponentType type) {
        this.type = type;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getBusinessDescription() {
        return businessDescription;
    }

    public void setBusinessDescription(String businessDescription) {
        this.businessDescription = businessDescription;
    }

    public String getDomainContext() {
        return domainContext;
    }

    public void setDomainContext(String domainContext) {
        this.domainContext = domainContext;
    }

    public List<String> getResponsibilities() {
        return responsibilities;
    }

    public void setResponsibilities(List<String> responsibilities) {
        this.responsibilities = responsibilities;
    }

    public List<String> getBusinessRules() {
        return businessRules;
    }

    public void setBusinessRules(List<String> businessRules) {
        this.businessRules = businessRules;
    }

    public List<String> getInvariants() {
        return invariants;
    }

    public void setInvariants(List<String> invariants) {
        this.invariants = invariants;
    }

    public List<RelatedConcept> getRelatedConcepts() {
        return relatedConcepts;
    }

    public void setRelatedConcepts(List<RelatedConcept> relatedConcepts) {
        this.relatedConcepts = relatedConcepts;
    }

    public List<BusinessMethod> getKeyMethods() {
        return keyMethods;
    }

    public void setKeyMethods(List<BusinessMethod> keyMethods) {
        this.keyMethods = keyMethods;
    }

    public List<String> getAnnotations() {
        return annotations;
    }

    public void setAnnotations(List<String> annotations) {
        this.annotations = annotations;
    }

    public String getEmbeddingText() {
        return embeddingText;
    }

    public void setEmbeddingText(String embeddingText) {
        this.embeddingText = embeddingText;
    }

    public float[] getEmbeddingVector() {
        return embeddingVector;
    }

    public void setEmbeddingVector(float[] embeddingVector) {
        this.embeddingVector = embeddingVector;
    }

    public String getSourceCodeHash() {
        return sourceCodeHash;
    }

    public void setSourceCodeHash(String sourceCodeHash) {
        this.sourceCodeHash = sourceCodeHash;
    }

    public LocalDateTime getAnalyzedAt() {
        return analyzedAt;
    }

    public void setAnalyzedAt(LocalDateTime analyzedAt) {
        this.analyzedAt = analyzedAt;
    }

    public String getAnalyzedBy() {
        return analyzedBy;
    }

    public void setAnalyzedBy(String analyzedBy) {
        this.analyzedBy = analyzedBy;
    }

    @Override
    public String toString() {
        return String.format("DomainComponentSemantics{type=%s, className='%s', context='%s'}",
                type, className, domainContext);
    }
}
