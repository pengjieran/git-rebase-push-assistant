# Arthas 脚本生成器国际化实现

## 实现方案

**方案 1：基于 IDE 语言环境自动生成对应语言的脚本**

生成的 bash 脚本会根据用户 IDE 的语言设置自动使用中文或英文。

### 实现细节

1. **Bundle 配置**
   - 在 `GitRebaseBundle.properties` 中添加了所有脚本相关的英文文本
   - 在 `GitRebaseBundle_zh_CN.properties` 中添加了对应的中文翻译

2. **代码修改**
   - `ArthasHotfixService.buildScript()` 方法使用 `GitRebaseBundle.message()` 替代硬编码文本
   - 脚本生成时自动根据系统 Locale 选择对应语言

3. **国际化文本范围**
   - Bash 脚本头部注释（Usage、Generated、Payload 等）
   - 脚本运行时的 echo 输出（进度信息、错误提示等）
   - 注意：Bash 变量名、命令本身仍保持英文（符合 shell 脚本规范）

### 示例对比

#### 英文环境生成的脚本：
```bash
#!/bin/bash
# Arthas Hotfix Script for TestClass
# Generated: 2024-11-25T14:30:00Z
# Payload: gzip + Base64 (raw 1024B -> gzip 512B)
#
# Usage:
#   1. Upload this script to the target server
#   2. Execute: bash TestClass_hotfix_1732546200000.sh
#   3. Attach Arthas to your Java process, then run the printed retransform command

echo "==> Arthas Hotfix Script for $CLASS_NAME"
echo "==> Decoding Base64 + gunzip to $CLASS_FILE..."
...
echo "ERROR: Failed to create .class file"
...
```

#### 中文环境生成的脚本：
```bash
#!/bin/bash
# Arthas 热修复脚本（类: TestClass）
# 生成时间: 2024-11-25T14:30:00Z
# 载荷: gzip + Base64（原始 1024B -> 压缩后 512B）
#
# 使用方法:
#   1. 上传此脚本到目标服务器
#   2. 执行: bash TestClass_hotfix_1732546200000.sh
#   3. 使用 Arthas 附加到 Java 进程，然后运行打印的 retransform 命令

echo "==> Arthas 热修复脚本（类: $CLASS_NAME）"
echo "==> 正在解码 Base64 并解压到 $CLASS_FILE..."
...
echo "错误: 创建 .class 文件失败"
...
```

## 测试方法

### 自动测试（通过 IDE 语言设置）

1. **测试中文脚本生成**：
   - 将 IntelliJ IDEA 语言设置为中文（Settings > Appearance & Behavior > System Settings > Language: 简体中文）
   - 重启 IDE
   - 右键点击任意 `.class` 文件 -> "生成 Arthas 热修复脚本"
   - 验证生成的脚本包含中文注释和消息

2. **测试英文脚本生成**：
   - 将 IntelliJ IDEA 语言设置为 English
   - 重启 IDE
   - 右键点击任意 `.class` 文件 -> "Generate Arthas Hotfix Script"
   - 验证生成的脚本包含英文注释和消息

### 手动验证

运行以下命令查看实际生成的脚本：

```bash
cd /c/sources/github/git-rebase-push-assistant
./gradlew runIde
```

在启动的 IDE 中：
1. 打开任意 Java 项目
2. 编译项目（生成 `.class` 文件）
3. 在 Project 视图中找到 `target/classes` 或 `build/classes` 下的任意 `.class` 文件
4. 右键点击 -> "Generate Arthas Hotfix Script" / "生成 Arthas 热修复脚本"
5. 在弹出的对话框中点击 "Copy to Clipboard" / "复制到剪贴板"
6. 粘贴到文本编辑器中查看生成的脚本内容

## 优势

1. **用户体验好** - 零配置，自动适配用户语言环境
2. **实现简单** - 复用现有的 Bundle 国际化机制
3. **维护方便** - 所有文案集中在 properties 文件中管理
4. **脚本体积不变** - 生成时决定语言，不会让脚本膨胀

## 相关文件

- `src/main/kotlin/com/examplecn/service/ArthasHotfixService.kt` - 脚本生成逻辑
- `src/main/resources/messages/GitRebaseBundle.properties` - 英文文案
- `src/main/resources/messages/GitRebaseBundle_zh_CN.properties` - 中文文案
- `src/main/kotlin/com/examplecn/bundle/GitRebaseBundle.kt` - Bundle 加载器
