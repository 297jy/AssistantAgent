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
package com.alibaba.assistant.agent.extension.ddd.analyzer;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainModelSemantics;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainScanResult;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent;

import java.util.List;

/**
 * 领域语义分析器接口。
 *
 * <p>调用LLM对扫描到的代码进行深度语义分析，提取业务含义、职责、规则等信息。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public interface DomainSemanticAnalyzer {

    /**
     * 分析单个领域组件的语义。
     *
     * @param component 扫描到的领域组件
     * @param projectId 项目ID
     * @return 组件语义信息
     */
    DomainComponentSemantics analyze(ScannedDomainComponent component, String projectId);

    /**
     * 批量分析领域组件。
     *
     * @param components 组件列表
     * @param projectId 项目ID
     * @return 语义信息列表
     */
    List<DomainComponentSemantics> analyzeBatch(List<ScannedDomainComponent> components, String projectId);

    /**
     * 分析整个扫描结果，包括组件间关系。
     *
     * @param scanResult 扫描结果
     * @return 领域模型整体语义
     */
    DomainModelSemantics analyzeAll(DomainScanResult scanResult);

    /**
     * 分析配置类
     */
    interface AnalyzerConfig {
        /**
         * 批量分析时的批次大小
         */
        int getBatchSize();
        
        /**
         * 并发请求数
         */
        int getConcurrentRequests();
        
        /**
         * 是否缓存分析结果
         */
        boolean isCacheEnabled();
        
        /**
         * 分析使用的模型名称
         */
        String getModelName();
    }
}
