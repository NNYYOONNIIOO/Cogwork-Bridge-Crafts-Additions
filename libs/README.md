# 本地开发依赖

从 Git 仓库检出时，本目录已包含下列两个开发依赖。若使用不含第三方模组的源码包，请按以下文件名和 SHA-256 补齐。

## Cogwork Bridge Forge

- 文件名：`cogworkbridge-forge-0.1.0-alpha.jar`
- 大小：5,517,230 字节
- SHA-256：`47FCD564F867E9E4744CB5C66EEE3070ADBB9BED3A25F731F95BCD528B67C86F`

客户端和服务端均需提供 `GogglesItem.isWornBy` 的桥接器构建。护目镜佩戴判定由桥接器负责，Baubles / BaublesEX 为可选联动。桥接器同版本名可能有不同构建。请优先用上面校验值对应的文件，可用 PowerShell 命令 `Get-FileHash -Algorithm SHA256 .\libs\cogworkbridge-forge-0.1.0-alpha.jar` 核对。Gradle 通过本地 flatDir 和 `fg.deobf` 使用该发行包，不会把它合并到本附属的 JAR 中。

## CraftTweaker 2

- 文件名：`CraftTweaker2-1.12-4.1.20.718.jar`
- 大小：1,616,256 字节
- SHA-256：`05BAE86D528274BE285E8AEAF0E70CF8210662C81268846D272281B932E39F97`

请放入原始发行包。这个版本包含同名的 `META-INF` 条目，ForgeGradle 3 直接重映射会失败。构建脚本只在工程 `.gradle/ct-dev/` 中生成去重的开发副本，再调用 `fg.deobf`；不改动原始发行包，也不将其打进附属。运行游戏时使用原始 CraftTweaker JAR，不要使用开发副本。脚本功能在游戏运行时可选，编译和测试则需要此依赖。

## 其他开发依赖

构建使用 `implementation fg.deobf("curse.maven:jei-238222:9728557")`（JEI 4.24.0.1043）。开发与测试有 JEI，发行包不包含 JEI；游戏内仅需要配方浏览功能的客户端须另装 JEI。测试类路径使用 Farmer's Future Delight 的类型定义；这些依赖由构建脚本声明，不需从游戏目录整批复制。运行游戏时还需要安装 Cogwork Bridge Forge 及其前置模组。

## 第三方许可

Cogwork Bridge Forge 的许可和第三方声明位于其 JAR 内的 `META-INF/licenses/`。CraftTweaker 2 的许可如下：

```text
MIT License

Copyright (c) 2019 CraftTweaker

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
