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
package com.alibaba.assistant.agent.extension.ddd.model;

import java.util.List;

/**
 * DDD阶段状态模型。
 *
 * <p>用于跟踪DDD三阶段工作流的当前状态和已确认的输出。
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DDDPhaseState {

    /**
     * 当前阶段
     */
    private Phase currentPhase;

    /**
     * 原始需求文本
     */
    private String originalRequirement;

    /**
     * 阶段一输出：领域模型
     */
    private DomainModel domainModel;

    /**
     * 阶段一是否已确认
     */
    private boolean phaseOneConfirmed;

    /**
     * 阶段二输出：业务流程列表
     */
    private List<BusinessFlow> businessFlows;

    /**
     * 阶段二是否已确认
     */
    private boolean phaseTwoConfirmed;

    /**
     * 阶段三输入：现有代码片段
     */
    private String existingCode;

    /**
     * 阶段三输出：生成的代码
     */
    private GeneratedCode generatedCode;

    /**
     * DDD阶段枚举
     */
    public enum Phase {
        /**
         * 初始化状态
         */
        INITIAL,
        
        /**
         * 阶段一：领域建模
         */
        PHASE_ONE_DOMAIN_MODELING,
        
        /**
         * 等待阶段一确认
         */
        AWAITING_PHASE_ONE_CONFIRMATION,
        
        /**
         * 阶段二：业务流程梳理
         */
        PHASE_TWO_BUSINESS_FLOW,
        
        /**
         * 等待阶段二确认
         */
        AWAITING_PHASE_TWO_CONFIRMATION,
        
        /**
         * 阶段三：代码生成
         */
        PHASE_THREE_CODE_GENERATION,
        
        /**
         * 已完成
         */
        COMPLETED
    }

    public DDDPhaseState() {
        this.currentPhase = Phase.INITIAL;
        this.phaseOneConfirmed = false;
        this.phaseTwoConfirmed = false;
    }

    // ============ 领域模型内部类 ============

    /**
     * 领域模型
     */
    public static class DomainModel {
        private List<SubDomain> subDomains;
        private List<BoundedContext> boundedContexts;
        private List<ContextMapping> contextMappings;

        public List<SubDomain> getSubDomains() {
            return subDomains;
        }

        public void setSubDomains(List<SubDomain> subDomains) {
            this.subDomains = subDomains;
        }

        public List<BoundedContext> getBoundedContexts() {
            return boundedContexts;
        }

        public void setBoundedContexts(List<BoundedContext> boundedContexts) {
            this.boundedContexts = boundedContexts;
        }

        public List<ContextMapping> getContextMappings() {
            return contextMappings;
        }

        public void setContextMappings(List<ContextMapping> contextMappings) {
            this.contextMappings = contextMappings;
        }
    }

    /**
     * 子域
     */
    public static class SubDomain {
        private String name;
        private SubDomainType type;
        private String justification;

        public enum SubDomainType {
            CORE, SUPPORTING, GENERIC
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public SubDomainType getType() {
            return type;
        }

        public void setType(SubDomainType type) {
            this.type = type;
        }

        public String getJustification() {
            return justification;
        }

        public void setJustification(String justification) {
            this.justification = justification;
        }
    }

    /**
     * 限界上下文
     */
    public static class BoundedContext {
        private String name;
        private String subDomain;
        private List<Aggregate> aggregates;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getSubDomain() {
            return subDomain;
        }

        public void setSubDomain(String subDomain) {
            this.subDomain = subDomain;
        }

        public List<Aggregate> getAggregates() {
            return aggregates;
        }

        public void setAggregates(List<Aggregate> aggregates) {
            this.aggregates = aggregates;
        }
    }

    /**
     * 聚合
     */
    public static class Aggregate {
        private String aggregateRootName;
        private String justification;
        private List<Entity> entities;
        private List<ValueObject> valueObjects;
        private List<DomainEvent> domainEvents;
        private List<DomainService> domainServices;

        public String getAggregateRootName() {
            return aggregateRootName;
        }

        public void setAggregateRootName(String aggregateRootName) {
            this.aggregateRootName = aggregateRootName;
        }

        public String getJustification() {
            return justification;
        }

        public void setJustification(String justification) {
            this.justification = justification;
        }

        public List<Entity> getEntities() {
            return entities;
        }

        public void setEntities(List<Entity> entities) {
            this.entities = entities;
        }

        public List<ValueObject> getValueObjects() {
            return valueObjects;
        }

        public void setValueObjects(List<ValueObject> valueObjects) {
            this.valueObjects = valueObjects;
        }

        public List<DomainEvent> getDomainEvents() {
            return domainEvents;
        }

        public void setDomainEvents(List<DomainEvent> domainEvents) {
            this.domainEvents = domainEvents;
        }

        public List<DomainService> getDomainServices() {
            return domainServices;
        }

        public void setDomainServices(List<DomainService> domainServices) {
            this.domainServices = domainServices;
        }
    }

    /**
     * 实体
     */
    public static class Entity {
        private String name;
        private String idProperty;
        private List<String> properties;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getIdProperty() {
            return idProperty;
        }

        public void setIdProperty(String idProperty) {
            this.idProperty = idProperty;
        }

        public List<String> getProperties() {
            return properties;
        }

        public void setProperties(List<String> properties) {
            this.properties = properties;
        }
    }

    /**
     * 值对象
     */
    public static class ValueObject {
        private String name;
        private String immutabilityFeature;
        private List<String> properties;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getImmutabilityFeature() {
            return immutabilityFeature;
        }

        public void setImmutabilityFeature(String immutabilityFeature) {
            this.immutabilityFeature = immutabilityFeature;
        }

        public List<String> getProperties() {
            return properties;
        }

        public void setProperties(List<String> properties) {
            this.properties = properties;
        }
    }

    /**
     * 领域事件
     */
    public static class DomainEvent {
        private String name;
        private String triggerTiming;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getTriggerTiming() {
            return triggerTiming;
        }

        public void setTriggerTiming(String triggerTiming) {
            this.triggerTiming = triggerTiming;
        }
    }

    /**
     * 领域服务
     */
    public static class DomainService {
        private String name;
        private String justification;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getJustification() {
            return justification;
        }

        public void setJustification(String justification) {
            this.justification = justification;
        }
    }

    /**
     * 上下文映射
     */
    public static class ContextMapping {
        private String sourceContext;
        private String targetContext;
        private MappingType mappingType;
        private String collaborationMethod;

        public enum MappingType {
            SHARED_KERNEL, CUSTOMER_SUPPLIER, CONFORMIST, 
            ANTICORRUPTION_LAYER, OPEN_HOST_SERVICE, PUBLISHED_LANGUAGE
        }

        public String getSourceContext() {
            return sourceContext;
        }

        public void setSourceContext(String sourceContext) {
            this.sourceContext = sourceContext;
        }

        public String getTargetContext() {
            return targetContext;
        }

        public void setTargetContext(String targetContext) {
            this.targetContext = targetContext;
        }

        public MappingType getMappingType() {
            return mappingType;
        }

        public void setMappingType(MappingType mappingType) {
            this.mappingType = mappingType;
        }

        public String getCollaborationMethod() {
            return collaborationMethod;
        }

        public void setCollaborationMethod(String collaborationMethod) {
            this.collaborationMethod = collaborationMethod;
        }
    }

    // ============ 业务流程内部类 ============

    /**
     * 业务流程
     */
    public static class BusinessFlow {
        private String name;
        private String triggerCondition;
        private List<String> involvedAggregates;
        private String primaryAggregate;
        private List<FlowStep> mainSuccessScenario;
        private List<ExceptionPath> exceptionPaths;
        private String designRationale;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getTriggerCondition() {
            return triggerCondition;
        }

        public void setTriggerCondition(String triggerCondition) {
            this.triggerCondition = triggerCondition;
        }

        public List<String> getInvolvedAggregates() {
            return involvedAggregates;
        }

        public void setInvolvedAggregates(List<String> involvedAggregates) {
            this.involvedAggregates = involvedAggregates;
        }

        public String getPrimaryAggregate() {
            return primaryAggregate;
        }

        public void setPrimaryAggregate(String primaryAggregate) {
            this.primaryAggregate = primaryAggregate;
        }

        public List<FlowStep> getMainSuccessScenario() {
            return mainSuccessScenario;
        }

        public void setMainSuccessScenario(List<FlowStep> mainSuccessScenario) {
            this.mainSuccessScenario = mainSuccessScenario;
        }

        public List<ExceptionPath> getExceptionPaths() {
            return exceptionPaths;
        }

        public void setExceptionPaths(List<ExceptionPath> exceptionPaths) {
            this.exceptionPaths = exceptionPaths;
        }

        public String getDesignRationale() {
            return designRationale;
        }

        public void setDesignRationale(String designRationale) {
            this.designRationale = designRationale;
        }
    }

    /**
     * 流程步骤
     */
    public static class FlowStep {
        private String description;
        private String operationObject;
        private String domainBehavior;
        private String stateTransition;
        private String eventTrigger;
        private String constraint;

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getOperationObject() {
            return operationObject;
        }

        public void setOperationObject(String operationObject) {
            this.operationObject = operationObject;
        }

        public String getDomainBehavior() {
            return domainBehavior;
        }

        public void setDomainBehavior(String domainBehavior) {
            this.domainBehavior = domainBehavior;
        }

        public String getStateTransition() {
            return stateTransition;
        }

        public void setStateTransition(String stateTransition) {
            this.stateTransition = stateTransition;
        }

        public String getEventTrigger() {
            return eventTrigger;
        }

        public void setEventTrigger(String eventTrigger) {
            this.eventTrigger = eventTrigger;
        }

        public String getConstraint() {
            return constraint;
        }

        public void setConstraint(String constraint) {
            this.constraint = constraint;
        }
    }

    /**
     * 异常路径
     */
    public static class ExceptionPath {
        private String condition;
        private String compensationBehavior;

        public String getCondition() {
            return condition;
        }

        public void setCondition(String condition) {
            this.condition = condition;
        }

        public String getCompensationBehavior() {
            return compensationBehavior;
        }

        public void setCompensationBehavior(String compensationBehavior) {
            this.compensationBehavior = compensationBehavior;
        }
    }

    // ============ 生成代码内部类 ============

    /**
     * 生成的代码
     */
    public static class GeneratedCode {
        private List<CodeFile> codeFiles;
        private List<String> integrationPoints;
        private List<String> riskWarnings;

        public List<CodeFile> getCodeFiles() {
            return codeFiles;
        }

        public void setCodeFiles(List<CodeFile> codeFiles) {
            this.codeFiles = codeFiles;
        }

        public List<String> getIntegrationPoints() {
            return integrationPoints;
        }

        public void setIntegrationPoints(List<String> integrationPoints) {
            this.integrationPoints = integrationPoints;
        }

        public List<String> getRiskWarnings() {
            return riskWarnings;
        }

        public void setRiskWarnings(List<String> riskWarnings) {
            this.riskWarnings = riskWarnings;
        }
    }

    /**
     * 代码文件
     */
    public static class CodeFile {
        private String fileName;
        private String packagePath;
        private CodeFileType type;
        private String content;
        private boolean isIncremental;

        public enum CodeFileType {
            AGGREGATE_ROOT, ENTITY, VALUE_OBJECT, 
            DOMAIN_EVENT, DOMAIN_SERVICE, REPOSITORY,
            APPLICATION_SERVICE, FACTORY
        }

        public String getFileName() {
            return fileName;
        }

        public void setFileName(String fileName) {
            this.fileName = fileName;
        }

        public String getPackagePath() {
            return packagePath;
        }

        public void setPackagePath(String packagePath) {
            this.packagePath = packagePath;
        }

        public CodeFileType getType() {
            return type;
        }

        public void setType(CodeFileType type) {
            this.type = type;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public boolean isIncremental() {
            return isIncremental;
        }

        public void setIncremental(boolean incremental) {
            isIncremental = incremental;
        }
    }

    // ============ Getters and Setters ============

    public Phase getCurrentPhase() {
        return currentPhase;
    }

    public void setCurrentPhase(Phase currentPhase) {
        this.currentPhase = currentPhase;
    }

    public String getOriginalRequirement() {
        return originalRequirement;
    }

    public void setOriginalRequirement(String originalRequirement) {
        this.originalRequirement = originalRequirement;
    }

    public DomainModel getDomainModel() {
        return domainModel;
    }

    public void setDomainModel(DomainModel domainModel) {
        this.domainModel = domainModel;
    }

    public boolean isPhaseOneConfirmed() {
        return phaseOneConfirmed;
    }

    public void setPhaseOneConfirmed(boolean phaseOneConfirmed) {
        this.phaseOneConfirmed = phaseOneConfirmed;
    }

    public List<BusinessFlow> getBusinessFlows() {
        return businessFlows;
    }

    public void setBusinessFlows(List<BusinessFlow> businessFlows) {
        this.businessFlows = businessFlows;
    }

    public boolean isPhaseTwoConfirmed() {
        return phaseTwoConfirmed;
    }

    public void setPhaseTwoConfirmed(boolean phaseTwoConfirmed) {
        this.phaseTwoConfirmed = phaseTwoConfirmed;
    }

    public String getExistingCode() {
        return existingCode;
    }

    public void setExistingCode(String existingCode) {
        this.existingCode = existingCode;
    }

    public GeneratedCode getGeneratedCode() {
        return generatedCode;
    }

    public void setGeneratedCode(GeneratedCode generatedCode) {
        this.generatedCode = generatedCode;
    }
}
