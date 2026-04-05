#!/bin/bash
# mygo-code project initialization script
# Run once to set up the project structure

set -e

PROJECT_ROOT="E:/soyo-github/mygo-code"
cd "$PROJECT_ROOT"

echo "=== mygo-code Init ==="

# Create Maven directory structure
mkdir -p src/main/java/com/anon/mygocode/{cli,config,llm,engine,tools,permissions,session,terminal,context,compact,commands,skills,memory,cost}
mkdir -p src/main/resources
mkdir -p src/test/java/com/anon/mygocode/{config,llm,engine,tools,permissions,session,context,compact,memory,cost}

echo "✓ Directory structure created"

# Verify Maven is available
if command -v mvn &> /dev/null; then
    echo "✓ Maven found: $(mvn --version | head -1)"
    mvn validate
    echo "✓ pom.xml validated"
else
    echo "⚠ Maven not found in PATH"
fi

echo "=== Init complete ==="
echo "Next: Run Coding Agent to implement features from claude-progress.txt"
