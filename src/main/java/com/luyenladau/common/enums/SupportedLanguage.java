package com.luyenladau.common.enums;

import lombok.Getter;

@Getter
public enum SupportedLanguage {

    PYTHON("python", "python:3.12-slim", "py", "python3 {file}"),
    JAVA("java", "eclipse-temurin:21-jdk", "java", "javac {file} && java -cp /workspace Main"),
    CPP("cpp", "gcc:13", "cpp", "g++ -o /workspace/main {file} && /workspace/main"),
    GO("go", "golang:1.22-alpine", "go", "go run {file}");

    private final String name;
    private final String dockerImage;
    private final String fileExtension;
    private final String compileAndRunCommand;

    SupportedLanguage(String name, String dockerImage, String fileExtension, String compileAndRunCommand) {
        this.name = name;
        this.dockerImage = dockerImage;
        this.fileExtension = fileExtension;
        this.compileAndRunCommand = compileAndRunCommand;
    }

    /**
     * Get the actual shell command to compile & run the code,
     * replacing {file} with the actual file path inside the container.
     */
    public String getExecutionCommand(String filePath) {
        return compileAndRunCommand.replace("{file}", filePath);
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
