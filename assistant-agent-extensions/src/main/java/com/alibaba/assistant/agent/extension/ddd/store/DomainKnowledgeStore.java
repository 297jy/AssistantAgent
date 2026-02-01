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
package com.alibaba.assistant.agent.extension.ddd.store;

import com.alibaba.assistant.agent.extension.ddd.analyzer.model.DomainComponentSemantics;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.DomainComponentType;
import com.alibaba.assistant.agent.extension.ddd.store.model.DomainComponentMatch;

import java.util.List;
import java.util.Optional;

/**
 * 领域知识存储接口。
 *
 * <p>将领域组件的语义信息Embedding后存入向量数据库，支持语义搜索。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public interface DomainKnowledgeStore {

    /**
     * 存储领域组件的语义信息。
     *
     * @param semantics 组件语义信息
     */
    void store(DomainComponentSemantics semantics);

    /**
     * 批量存储语义信息。
     *
     * @param semanticsList 语义信息列表
     */
    void storeAll(List<DomainComponentSemantics> semanticsList);

    /**
     * 根据业务描述搜索相似的领域组件。
     *
     * @param businessDescription 业务描述
     * @param topK 返回结果数量
     * @return 匹配结果列表
     */
    List<DomainComponentMatch> searchByDescription(String businessDescription, int topK);

    /**
     * 根据业务描述在指定项目中搜索。
     *
     * @param businessDescription 业务描述
     * @param projectId 项目ID
     * @param topK 返回结果数量
     * @return 匹配结果列表
     */
    List<DomainComponentMatch> searchByDescription(String businessDescription, String projectId, int topK);

    /**
     * 根据需求描述检索可能相关的现有领域模型。
     *
     * @param requirement 需求描述
     * @param projectId 项目ID
     * @param topK 返回结果数量
     * @return 匹配结果列表
     */
    List<DomainComponentMatch> searchByRequirement(String requirement, String projectId, int topK);

    /**
     * 根据组件类型过滤搜索。
     *
     * @param query 查询文本
     * @param projectId 项目ID
     * @param types 组件类型列表
     * @param topK 返回结果数量
     * @return 匹配结果列表
     */
    List<DomainComponentMatch> searchByTypeFilter(String query, String projectId, 
                                                   List<DomainComponentType> types, int topK);

    /**
     * 根据类名精确查找。
     *
     * @param className 类名
     * @param projectId 项目ID
     * @return 组件语义信息
     */
    Optional<DomainComponentSemantics> findByClassName(String className, String projectId);

    /**
     * 根据全限定名精确查找。
     *
     * @param fullyQualifiedName 全限定名
     * @param projectId 项目ID
     * @return 组件语义信息
     */
    Optional<DomainComponentSemantics> findByFullyQualifiedName(String fullyQualifiedName, String projectId);

    /**
     * 根据组件ID查找。
     *
     * @param componentId 组件ID
     * @return 组件语义信息
     */
    Optional<DomainComponentSemantics> findById(String componentId);

    /**
     * 获取项目的所有组件语义。
     *
     * @param projectId 项目ID
     * @return 组件语义列表
     */
    List<DomainComponentSemantics> findAllByProject(String projectId);

    /**
     * 更新组件语义信息。
     *
     * @param semantics 更新后的语义信息
     */
    void update(DomainComponentSemantics semantics);

    /**
     * 删除组件语义信息。
     *
     * @param componentId 组件ID
     */
    void delete(String componentId);

    /**
     * 删除项目的所有组件语义。
     *
     * @param projectId 项目ID
     */
    void deleteByProject(String projectId);

    /**
     * 根据文件路径删除组件语义。
     *
     * @param projectId 项目ID
     * @param filePath 文件路径（相对路径）
     */
    void deleteByFilePath(String projectId, String filePath);

    /**
     * 检查组件是否需要更新（基于源码哈希）。
     *
     * @param className 类名
     * @param projectId 项目ID
     * @param sourceCodeHash 新的源码哈希
     * @return 如果需要更新返回true
     */
    boolean needsUpdate(String className, String projectId, String sourceCodeHash);

    /**
     * 获取存储统计信息。
     *
     * @return 统计信息
     */
    StoreStatistics getStatistics();

    /**
     * 存储统计信息
     */
    interface StoreStatistics {
        /**
         * 总组件数
         */
        long getTotalComponents();
        
        /**
         * 项目数
         */
        long getProjectCount();
        
        /**
         * 按类型统计
         */
        java.util.Map<DomainComponentType, Long> getCountByType();
    }
}
