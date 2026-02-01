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
package com.alibaba.assistant.agent.extension.ddd.scanner;

import com.alibaba.assistant.agent.extension.ddd.scanner.model.*;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent.FieldInfo;
import com.alibaba.assistant.agent.extension.ddd.scanner.model.ScannedDomainComponent.MethodInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 默认项目领域扫描器实现。
 *
 * <p>支持4种识别策略：
 * <ul>
 * <li>注解识别：@Entity, @AggregateRoot, @ValueObject等</li>
 * <li>命名约定：*Aggregate, *Event, *Repository等</li>
 * <li>包结构：domain.aggregate.*, domain.event.*等</li>
 * <li>继承关系：extends AggregateRoot, implements DomainEvent等</li>
 * </ul>
 *
 * @author Assistant Agent Team
 * @since 1.0.0
 */
public class DefaultProjectDomainScanner implements ProjectDomainScanner {

    private static final Logger logger = LoggerFactory.getLogger(DefaultProjectDomainScanner.class);

    // ============ 正则表达式模式 ============

    // 包声明
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("package\\s+([\\w.]+)\\s*;");
    
    // 类声明（支持public/abstract/final等修饰符）
    private static final Pattern CLASS_PATTERN = Pattern.compile(
            "(public|protected|private)?\\s*(abstract|final)?\\s*(class|interface|enum)\\s+(\\w+)" +
            "(?:\\s+extends\\s+([\\w<>,\\s]+))?" +
            "(?:\\s+implements\\s+([\\w<>,\\s]+))?");
    
    // 注解
    private static final Pattern ANNOTATION_PATTERN = Pattern.compile("@(\\w+)(?:\\([^)]*\\))?");
    
    // 字段
    private static final Pattern FIELD_PATTERN = Pattern.compile(
            "(?:@\\w+(?:\\([^)]*\\))?\\s*)*" +
            "(private|protected|public)?\\s+(static\\s+)?(final\\s+)?([\\w<>,\\s]+)\\s+(\\w+)\\s*[;=]");
    
    // 方法
    private static final Pattern METHOD_PATTERN = Pattern.compile(
            "(?:@\\w+(?:\\([^)]*\\))?\\s*)*" +
            "(public|protected|private)?\\s+(static\\s+)?(\\w+(?:<[\\w<>,\\s]+>)?)\\s+(\\w+)\\s*\\(([^)]*)\\)");

    // ============ 注解识别规则 ============

    private static final Map<String, DomainComponentType> ANNOTATION_TYPE_MAP = new HashMap<>();
    static {
        // JPA注解
        ANNOTATION_TYPE_MAP.put("Entity", DomainComponentType.ENTITY);
        ANNOTATION_TYPE_MAP.put("Embeddable", DomainComponentType.VALUE_OBJECT);
        
        // DDD注解
        ANNOTATION_TYPE_MAP.put("AggregateRoot", DomainComponentType.AGGREGATE_ROOT);
        ANNOTATION_TYPE_MAP.put("DomainEntity", DomainComponentType.ENTITY);
        ANNOTATION_TYPE_MAP.put("ValueObject", DomainComponentType.VALUE_OBJECT);
        ANNOTATION_TYPE_MAP.put("DomainService", DomainComponentType.DOMAIN_SERVICE);
        ANNOTATION_TYPE_MAP.put("DomainEvent", DomainComponentType.DOMAIN_EVENT);
        
        // Spring注解（配合其他规则使用）
        ANNOTATION_TYPE_MAP.put("Service", DomainComponentType.DOMAIN_SERVICE);
        ANNOTATION_TYPE_MAP.put("Repository", DomainComponentType.REPOSITORY);
    }

    // ============ 命名约定识别规则 ============

    private static final Map<Pattern, DomainComponentType> NAMING_CONVENTION_MAP = new LinkedHashMap<>();
    static {
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*Aggregate$"), DomainComponentType.AGGREGATE_ROOT);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*AggregateRoot$"), DomainComponentType.AGGREGATE_ROOT);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*Event$"), DomainComponentType.DOMAIN_EVENT);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*DomainEvent$"), DomainComponentType.DOMAIN_EVENT);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*Repository$"), DomainComponentType.REPOSITORY);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*DomainService$"), DomainComponentType.DOMAIN_SERVICE);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*ApplicationService$"), DomainComponentType.APPLICATION_SERVICE);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*AppService$"), DomainComponentType.APPLICATION_SERVICE);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*Factory$"), DomainComponentType.FACTORY);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*Specification$"), DomainComponentType.SPECIFICATION);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*VO$"), DomainComponentType.VALUE_OBJECT);
        NAMING_CONVENTION_MAP.put(Pattern.compile(".*ValueObject$"), DomainComponentType.VALUE_OBJECT);
    }

    // ============ 包结构识别规则 ============

    private static final Map<Pattern, DomainComponentType> PACKAGE_STRUCTURE_MAP = new LinkedHashMap<>();
    static {
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.aggregate\\..*"), DomainComponentType.AGGREGATE_ROOT);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.model\\..*"), DomainComponentType.ENTITY);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.entity\\..*"), DomainComponentType.ENTITY);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.vo\\..*"), DomainComponentType.VALUE_OBJECT);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.valueobject\\..*"), DomainComponentType.VALUE_OBJECT);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.event\\..*"), DomainComponentType.DOMAIN_EVENT);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.service\\..*"), DomainComponentType.DOMAIN_SERVICE);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.domain\\.repository\\..*"), DomainComponentType.REPOSITORY);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.application\\..*"), DomainComponentType.APPLICATION_SERVICE);
        PACKAGE_STRUCTURE_MAP.put(Pattern.compile(".*\\.infrastructure\\.repository\\..*"), DomainComponentType.REPOSITORY);
    }

    // ============ 继承/实现关系识别规则 ============

    private static final Map<String, DomainComponentType> INHERITANCE_MAP = new HashMap<>();
    static {
        INHERITANCE_MAP.put("AggregateRoot", DomainComponentType.AGGREGATE_ROOT);
        INHERITANCE_MAP.put("AbstractAggregateRoot", DomainComponentType.AGGREGATE_ROOT);
        INHERITANCE_MAP.put("Entity", DomainComponentType.ENTITY);
        INHERITANCE_MAP.put("AbstractEntity", DomainComponentType.ENTITY);
        INHERITANCE_MAP.put("ValueObject", DomainComponentType.VALUE_OBJECT);
        INHERITANCE_MAP.put("DomainEvent", DomainComponentType.DOMAIN_EVENT);
        INHERITANCE_MAP.put("ApplicationEvent", DomainComponentType.DOMAIN_EVENT);
        INHERITANCE_MAP.put("JpaRepository", DomainComponentType.REPOSITORY);
        INHERITANCE_MAP.put("CrudRepository", DomainComponentType.REPOSITORY);
    }

    @Override
    public DomainScanResult scan(Path projectPath, ScanOptions options) {
        logger.info("开始扫描项目: {}", projectPath);
        long startTime = System.currentTimeMillis();

        DomainScanResult result = new DomainScanResult();
        result.setProjectPath(projectPath);
        
        DomainScanResult.ScanStatistics stats = new DomainScanResult.ScanStatistics();
        DomainScanResult.CodeStyleInfo codeStyle = new DomainScanResult.CodeStyleInfo();
        
        Set<String> allPackages = new HashSet<>();
        List<String> allAnnotations = new ArrayList<>();
        int totalFiles = 0;
        int javaFiles = 0;

        try {
            // 查找所有Java文件
            List<Path> javaFilePaths = findJavaFiles(projectPath, options);
            
            for (Path javaFile : javaFilePaths) {
                totalFiles++;
                
                if (options.getMaxFiles() > 0 && javaFiles >= options.getMaxFiles()) {
                    logger.info("已达到最大扫描文件数限制: {}", options.getMaxFiles());
                    break;
                }

                try {
                    String sourceCode = options.isReadSourceCode() 
                            ? Files.readString(javaFile, StandardCharsets.UTF_8)
                            : readFirstNLines(javaFile, 100);
                    
                    javaFiles++;
                    
                    // 解析Java文件
                    ParsedJavaFile parsed = parseJavaFile(sourceCode, javaFile);
                    if (parsed == null) continue;
                    
                    allPackages.add(parsed.packageName);
                    allAnnotations.addAll(parsed.annotations);
                    
                    // 识别组件类型
                    ComponentDetectionResult detection = detectComponentType(parsed, options);
                    
                    if (detection != null && detection.confidence >= options.getMinConfidence()) {
                        ScannedDomainComponent component = buildComponent(parsed, detection, options);
                        result.addComponent(component);
                    }
                    
                } catch (IOException e) {
                    logger.warn("读取文件失败: {}", javaFile, e);
                }
            }

            // 构建包结构信息
            PackageStructure packageStructure = buildPackageStructure(allPackages);
            result.setPackageStructure(packageStructure);

            // 分析代码风格
            analyzeCodeStyle(codeStyle, allAnnotations);
            result.setCodeStyle(codeStyle);

            // 设置统计信息
            stats.setTotalFilesScanned(totalFiles);
            stats.setJavaFilesScanned(javaFiles);
            stats.setComponentsDetected(result.getTotalComponentCount());
            stats.setScanDurationMs(System.currentTimeMillis() - startTime);
            
            // 统计各类型组件数量
            Map<DomainComponentType, Integer> countByType = new HashMap<>();
            for (DomainComponentType type : DomainComponentType.values()) {
                int count = result.getComponentsByType(type).size();
                if (count > 0) {
                    countByType.put(type, count);
                }
            }
            stats.setComponentCountByType(countByType);
            result.setStatistics(stats);

            logger.info("扫描完成: 扫描{}个文件, 识别{}个组件, 耗时{}ms",
                    javaFiles, result.getTotalComponentCount(), stats.getScanDurationMs());

        } catch (Exception e) {
            logger.error("扫描项目失败: {}", projectPath, e);
        }

        return result;
    }

    private List<Path> findJavaFiles(Path projectPath, ScanOptions options) throws IOException {
        List<Path> javaFiles = new ArrayList<>();
        
        Files.walkFileTree(projectPath, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (file.toString().endsWith(".java")) {
                    String relativePath = projectPath.relativize(file).toString();
                    
                    // 检查排除模式
                    boolean excluded = options.getExcludePatterns().stream()
                            .anyMatch(pattern -> relativePath.matches(pattern) || 
                                     file.getFileName().toString().matches(pattern));
                    
                    if (!excluded) {
                        // 检查包含模式
                        if (options.getIncludePatterns().isEmpty()) {
                            javaFiles.add(file);
                        } else {
                            boolean included = options.getIncludePatterns().stream()
                                    .anyMatch(pattern -> relativePath.contains(pattern.replace(".", "/")));
                            if (included) {
                                javaFiles.add(file);
                            }
                        }
                    }
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                String dirName = dir.getFileName().toString();
                // 跳过常见的非源码目录
                if (dirName.equals("target") || dirName.equals("build") || 
                    dirName.equals("node_modules") || dirName.equals(".git") ||
                    dirName.equals(".idea") || dirName.equals("test")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        
        return javaFiles;
    }

    private String readFirstNLines(Path file, int n) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            lines.limit(n).forEach(line -> sb.append(line).append("\n"));
        }
        return sb.toString();
    }

    private ParsedJavaFile parseJavaFile(String sourceCode, Path filePath) {
        ParsedJavaFile parsed = new ParsedJavaFile();
        parsed.filePath = filePath;
        parsed.sourceCode = sourceCode;

        // 解析包名
        Matcher packageMatcher = PACKAGE_PATTERN.matcher(sourceCode);
        if (packageMatcher.find()) {
            parsed.packageName = packageMatcher.group(1);
        }

        // 解析类声明
        Matcher classMatcher = CLASS_PATTERN.matcher(sourceCode);
        if (classMatcher.find()) {
            parsed.className = classMatcher.group(4);
            parsed.superClass = classMatcher.group(5);
            String implementsStr = classMatcher.group(6);
            if (implementsStr != null) {
                parsed.interfaces = Arrays.asList(implementsStr.split(",\\s*"));
            }
            parsed.isInterface = "interface".equals(classMatcher.group(3));
        } else {
            return null; // 无法解析类声明
        }

        // 解析注解
        Matcher annotationMatcher = ANNOTATION_PATTERN.matcher(sourceCode);
        while (annotationMatcher.find()) {
            parsed.annotations.add(annotationMatcher.group(1));
        }

        // 解析字段
        Matcher fieldMatcher = FIELD_PATTERN.matcher(sourceCode);
        while (fieldMatcher.find()) {
            FieldInfo field = new FieldInfo();
            field.setName(fieldMatcher.group(5));
            field.setType(fieldMatcher.group(4).trim());
            
            // 检查是否是ID字段
            String fieldContext = sourceCode.substring(
                    Math.max(0, fieldMatcher.start() - 50), fieldMatcher.start());
            if (fieldContext.contains("@Id") || field.getName().equalsIgnoreCase("id")) {
                field.setId(true);
            }
            
            parsed.fields.add(field);
        }

        // 解析方法
        Matcher methodMatcher = METHOD_PATTERN.matcher(sourceCode);
        while (methodMatcher.find()) {
            MethodInfo method = new MethodInfo();
            method.setName(methodMatcher.group(4));
            method.setReturnType(methodMatcher.group(3));
            method.setPublic("public".equals(methodMatcher.group(1)));
            
            String params = methodMatcher.group(5);
            if (params != null && !params.isBlank()) {
                String[] paramArray = params.split(",");
                List<String> paramTypes = new ArrayList<>();
                for (String param : paramArray) {
                    String[] parts = param.trim().split("\\s+");
                    if (parts.length >= 1) {
                        paramTypes.add(parts[0]);
                    }
                }
                method.setParameterTypes(paramTypes);
            }
            
            parsed.methods.add(method);
        }

        // 计算源码哈希
        parsed.sourceCodeHash = calculateHash(sourceCode);

        return parsed;
    }

    private ComponentDetectionResult detectComponentType(ParsedJavaFile parsed, ScanOptions options) {
        List<ComponentDetectionResult> detections = new ArrayList<>();

        // 1. 注解识别
        if (options.isScanAnnotations()) {
            for (String annotation : parsed.annotations) {
                DomainComponentType type = ANNOTATION_TYPE_MAP.get(annotation);
                if (type != null) {
                    detections.add(new ComponentDetectionResult(type, DetectionMethod.ANNOTATION, 0.95));
                }
            }
        }

        // 2. 继承关系识别
        if (options.isScanInheritance()) {
            if (parsed.superClass != null) {
                // 提取简单类名
                String simpleSuperClass = parsed.superClass.replaceAll("<.*>", "").trim();
                if (simpleSuperClass.contains(".")) {
                    simpleSuperClass = simpleSuperClass.substring(simpleSuperClass.lastIndexOf('.') + 1);
                }
                
                DomainComponentType type = INHERITANCE_MAP.get(simpleSuperClass);
                if (type != null) {
                    detections.add(new ComponentDetectionResult(type, DetectionMethod.INHERITANCE, 0.90));
                }
            }
            
            for (String iface : parsed.interfaces) {
                String simpleInterface = iface.replaceAll("<.*>", "").trim();
                DomainComponentType type = INHERITANCE_MAP.get(simpleInterface);
                if (type != null) {
                    detections.add(new ComponentDetectionResult(type, DetectionMethod.INTERFACE_IMPLEMENTATION, 0.85));
                }
            }
        }

        // 3. 命名约定识别
        if (options.isScanNamingConvention()) {
            for (Map.Entry<Pattern, DomainComponentType> entry : NAMING_CONVENTION_MAP.entrySet()) {
                if (entry.getKey().matcher(parsed.className).matches()) {
                    detections.add(new ComponentDetectionResult(entry.getValue(), DetectionMethod.NAMING_CONVENTION, 0.75));
                    break;
                }
            }
        }

        // 4. 包结构识别
        if (options.isScanPackageStructure() && parsed.packageName != null) {
            for (Map.Entry<Pattern, DomainComponentType> entry : PACKAGE_STRUCTURE_MAP.entrySet()) {
                if (entry.getKey().matcher(parsed.packageName).matches()) {
                    detections.add(new ComponentDetectionResult(entry.getValue(), DetectionMethod.PACKAGE_STRUCTURE, 0.70));
                    break;
                }
            }
        }

        // 选择置信度最高的结果
        if (detections.isEmpty()) {
            return null;
        }

        // 如果多个策略得出相同类型，提高置信度
        Map<DomainComponentType, List<ComponentDetectionResult>> groupedByType = new HashMap<>();
        for (ComponentDetectionResult detection : detections) {
            groupedByType.computeIfAbsent(detection.type, k -> new ArrayList<>()).add(detection);
        }

        ComponentDetectionResult best = null;
        double bestScore = 0;
        
        for (Map.Entry<DomainComponentType, List<ComponentDetectionResult>> entry : groupedByType.entrySet()) {
            List<ComponentDetectionResult> typeDetections = entry.getValue();
            double maxConfidence = typeDetections.stream()
                    .mapToDouble(d -> d.confidence)
                    .max()
                    .orElse(0);
            
            // 多种方式识别出相同类型，提高置信度
            double combinedScore = Math.min(1.0, maxConfidence + (typeDetections.size() - 1) * 0.05);
            
            if (combinedScore > bestScore) {
                bestScore = combinedScore;
                best = new ComponentDetectionResult(
                        entry.getKey(),
                        typeDetections.size() > 1 ? DetectionMethod.COMBINED : typeDetections.get(0).method,
                        combinedScore
                );
            }
        }

        return best;
    }

    private ScannedDomainComponent buildComponent(ParsedJavaFile parsed, ComponentDetectionResult detection, ScanOptions options) {
        return ScannedDomainComponent.builder()
                .className(parsed.className)
                .fullyQualifiedName(parsed.packageName + "." + parsed.className)
                .packageName(parsed.packageName)
                .filePath(parsed.filePath)
                .sourceCode(options.isReadSourceCode() ? parsed.sourceCode : null)
                .type(detection.type)
                .annotations(parsed.annotations)
                .detectionMethod(detection.method)
                .confidence(detection.confidence)
                .superClass(parsed.superClass)
                .interfaces(parsed.interfaces)
                .fields(parsed.fields)
                .methods(parsed.methods)
                .sourceCodeHash(parsed.sourceCodeHash)
                .build();
    }

    private PackageStructure buildPackageStructure(Set<String> allPackages) {
        PackageStructure.Builder builder = PackageStructure.builder();
        builder.allPackages(allPackages);

        // 找到基础包（最短公共前缀）
        String basePackage = findCommonPackagePrefix(allPackages);
        builder.basePackage(basePackage);

        // 推断分层结构
        for (String pkg : allPackages) {
            if (pkg.contains(".domain.") || pkg.endsWith(".domain")) {
                builder.addLayerMapping("domain", pkg);
            } else if (pkg.contains(".application.") || pkg.endsWith(".application")) {
                builder.addLayerMapping("application", pkg);
            } else if (pkg.contains(".infrastructure.") || pkg.endsWith(".infrastructure")) {
                builder.addLayerMapping("infrastructure", pkg);
            } else if (pkg.contains(".interfaces.") || pkg.endsWith(".interfaces") ||
                       pkg.contains(".api.") || pkg.endsWith(".api")) {
                builder.addLayerMapping("interfaces", pkg);
            } else if (pkg.contains(".adapter.") || pkg.endsWith(".adapter")) {
                builder.addLayerMapping("adapter", pkg);
            } else if (pkg.contains(".port.") || pkg.endsWith(".port")) {
                builder.addLayerMapping("port", pkg);
            }
        }

        // 推断架构风格
        Map<String, String> layerMapping = builder.build().getLayerMapping();
        if (layerMapping.containsKey("port") && layerMapping.containsKey("adapter")) {
            builder.architectureStyle(PackageStructure.DDDArchitectureStyle.HEXAGONAL);
        } else if (layerMapping.containsKey("domain") && layerMapping.containsKey("application") &&
                   layerMapping.containsKey("infrastructure")) {
            builder.architectureStyle(PackageStructure.DDDArchitectureStyle.LAYERED);
        }

        return builder.build();
    }

    private String findCommonPackagePrefix(Set<String> packages) {
        if (packages.isEmpty()) return "";
        
        String[] first = packages.iterator().next().split("\\.");
        int commonLength = first.length;
        
        for (String pkg : packages) {
            String[] parts = pkg.split("\\.");
            int i = 0;
            while (i < commonLength && i < parts.length && first[i].equals(parts[i])) {
                i++;
            }
            commonLength = i;
        }
        
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < commonLength; i++) {
            if (i > 0) sb.append(".");
            sb.append(first[i]);
        }
        return sb.toString();
    }

    private void analyzeCodeStyle(DomainScanResult.CodeStyleInfo codeStyle, List<String> allAnnotations) {
        Set<String> annotationSet = new HashSet<>(allAnnotations);
        
        codeStyle.setUsesLombok(annotationSet.contains("Data") || annotationSet.contains("Getter") ||
                               annotationSet.contains("Setter") || annotationSet.contains("Builder"));
        codeStyle.setUsesJpa(annotationSet.contains("Entity") || annotationSet.contains("Table") ||
                            annotationSet.contains("Id") || annotationSet.contains("Column"));
        codeStyle.setUsesSpring(annotationSet.contains("Service") || annotationSet.contains("Repository") ||
                               annotationSet.contains("Component") || annotationSet.contains("Autowired"));
        codeStyle.setUsesDddAnnotations(annotationSet.contains("AggregateRoot") ||
                                        annotationSet.contains("DomainEvent") ||
                                        annotationSet.contains("ValueObject"));
        
        // 找出最常用的注解
        Map<String, Integer> annotationCount = new HashMap<>();
        for (String annotation : allAnnotations) {
            annotationCount.merge(annotation, 1, Integer::sum);
        }
        
        List<String> commonAnnotations = annotationCount.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(10)
                .map(Map.Entry::getKey)
                .toList();
        codeStyle.setCommonAnnotations(commonAnnotations);
    }

    private String calculateHash(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return String.valueOf(content.hashCode());
        }
    }

    // ============ 内部类 ============

    private static class ParsedJavaFile {
        Path filePath;
        String sourceCode;
        String packageName;
        String className;
        String superClass;
        List<String> interfaces = new ArrayList<>();
        List<String> annotations = new ArrayList<>();
        List<FieldInfo> fields = new ArrayList<>();
        List<MethodInfo> methods = new ArrayList<>();
        boolean isInterface;
        String sourceCodeHash;
    }

    private static class ComponentDetectionResult {
        DomainComponentType type;
        DetectionMethod method;
        double confidence;

        ComponentDetectionResult(DomainComponentType type, DetectionMethod method, double confidence) {
            this.type = type;
            this.method = method;
            this.confidence = confidence;
        }
    }
}
