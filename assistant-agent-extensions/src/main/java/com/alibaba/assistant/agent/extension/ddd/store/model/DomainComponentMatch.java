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
package com.alibaba.assistant.agent.extension.ddd.store.model;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;

/**
 * 领域组件匹配结果。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DomainComponentMatch {

    /**
     * 匹配到的组件语义信息
     */
    private DomainComponentSemantics semantics;
    
    /**
     * 相似度分数 (0.0 - 1.0)
     */
    private double similarityScore;
    
    /**
     * 匹配原因说明
     */
    private String matchReason;
    
    /**
     * 建议的操作
     */
    private SuggestedAction suggestedAction;

    /**
     * 建议操作枚举
     */
    public enum SuggestedAction {
        /**
         * 直接复用现有组件
         */
        REUSE("复用", "该组件完全满足需求，可直接复用"),
        
        /**
         * 扩展现有组件
         */
        EXTEND("扩展", "该组件部分满足需求，建议在此基础上扩展"),
        
        /**
         * 修改现有组件
         */
        MODIFY("修改", "该组件与需求相关，需要修改以适应新需求"),
        
        /**
         * 创建新组件
         */
        CREATE_NEW("新建", "现有代码库中没有相似组件，需要新建"),
        
        /**
         * 合并到现有组件
         */
        MERGE("合并", "新需求可以合并到现有组件中"),
        
        /**
         * 参考现有组件
         */
        REFERENCE("参考", "可参考该组件的实现方式");

        private final String label;
        private final String description;

        SuggestedAction(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public String getLabel() {
            return label;
        }

        public String getDescription() {
            return description;
        }
    }

    // ============ 构造方法 ============

    public DomainComponentMatch() {}

    public DomainComponentMatch(DomainComponentSemantics semantics, double similarityScore) {
        this.semantics = semantics;
        this.similarityScore = similarityScore;
        this.suggestedAction = inferSuggestedAction(similarityScore);
    }

    public DomainComponentMatch(DomainComponentSemantics semantics, double similarityScore, String matchReason) {
        this(semantics, similarityScore);
        this.matchReason = matchReason;
    }

    // ============ 静态工厂方法 ============

    /**
     * 创建高相似度匹配结果
     */
    public static DomainComponentMatch highMatch(DomainComponentSemantics semantics, double score, String reason) {
        DomainComponentMatch match = new DomainComponentMatch(semantics, score, reason);
        match.setSuggestedAction(SuggestedAction.REUSE);
        return match;
    }

    /**
     * 创建中等相似度匹配结果
     */
    public static DomainComponentMatch mediumMatch(DomainComponentSemantics semantics, double score, String reason) {
        DomainComponentMatch match = new DomainComponentMatch(semantics, score, reason);
        match.setSuggestedAction(SuggestedAction.EXTEND);
        return match;
    }

    /**
     * 创建低相似度匹配结果
     */
    public static DomainComponentMatch lowMatch(DomainComponentSemantics semantics, double score, String reason) {
        DomainComponentMatch match = new DomainComponentMatch(semantics, score, reason);
        match.setSuggestedAction(SuggestedAction.REFERENCE);
        return match;
    }

    // ============ 私有方法 ============

    private SuggestedAction inferSuggestedAction(double score) {
        if (score >= 0.9) {
            return SuggestedAction.REUSE;
        } else if (score >= 0.75) {
            return SuggestedAction.EXTEND;
        } else if (score >= 0.6) {
            return SuggestedAction.MODIFY;
        } else if (score >= 0.4) {
            return SuggestedAction.REFERENCE;
        } else {
            return SuggestedAction.CREATE_NEW;
        }
    }

    // ============ Getters and Setters ============

    public DomainComponentSemantics getSemantics() {
        return semantics;
    }

    public void setSemantics(DomainComponentSemantics semantics) {
        this.semantics = semantics;
    }

    public double getSimilarityScore() {
        return similarityScore;
    }

    public void setSimilarityScore(double similarityScore) {
        this.similarityScore = similarityScore;
    }

    public String getMatchReason() {
        return matchReason;
    }

    public void setMatchReason(String matchReason) {
        this.matchReason = matchReason;
    }

    public SuggestedAction getSuggestedAction() {
        return suggestedAction;
    }

    public void setSuggestedAction(SuggestedAction suggestedAction) {
        this.suggestedAction = suggestedAction;
    }

    @Override
    public String toString() {
        return String.format("DomainComponentMatch{className='%s', score=%.2f, action=%s}",
                semantics != null ? semantics.getClassName() : "null",
                similarityScore,
                suggestedAction);
    }
}
