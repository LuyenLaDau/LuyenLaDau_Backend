package com.luyenladau.common.enums;

import lombok.Getter;

@Getter
public enum SupportedLanguage {

    PYTHON("python", "python:3.12-slim", "py", "python3 {file}", 71),
    JAVASCRIPT("javascript", "node:20-slim", "js", "node {file}", 63),
    JAVA("java", "eclipse-temurin:21-jdk", "java", "javac -d {dir} {file} && java -cp {dir} Main", 62),
    CPP("cpp", "gcc:13", "cpp", "g++ -std=c++17 -o {dir}/main {file} && {dir}/main", 54),
    GO("go", "golang:1.22-alpine", "go", "GOPATH=/tmp/go GOCACHE=/tmp/go-cache GOTMPDIR={dir} go run {file}", 60);

    private final String name;
    private final String dockerImage;
    private final String fileExtension;
    private final String compileAndRunCommand;

    /**
     * Judge0 CE language ID.
     * See: https://ce.judge0.com/languages
     * 71 = Python 3.8.1, 62 = Java OpenJDK 13, 54 = C++ GCC 9.2.0, 60 = Go 1.13.5
     */
    private final int judge0LanguageId;

    SupportedLanguage(String name, String dockerImage, String fileExtension,
                      String compileAndRunCommand, int judge0LanguageId) {
        this.name = name;
        this.dockerImage = dockerImage;
        this.fileExtension = fileExtension;
        this.compileAndRunCommand = compileAndRunCommand;
        this.judge0LanguageId = judge0LanguageId;
    }

    /**
     * Get the actual shell command to compile & run the code,
     * replacing {file} with the actual file path inside the container.
     */
    public String getExecutionCommand(String filePath, String workspaceDir) {
        return compileAndRunCommand.replace("{file}", filePath).replace("{dir}", workspaceDir);
    }

    /**
     * Lookup language by name (case-insensitive).
     */
    public static SupportedLanguage fromName(String name) {
        for (SupportedLanguage lang : values()) {
            if (lang.name.equalsIgnoreCase(name)) {
                return lang;
            }
        }
        throw new IllegalArgumentException("Unsupported language: " + name);
    }
}
