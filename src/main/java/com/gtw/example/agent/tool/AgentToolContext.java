package com.gtw.example.agent.tool;

import java.nio.file.Path;

public record AgentToolContext(Path workingDirectory, String sessionId) {
}
