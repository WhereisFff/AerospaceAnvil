# 航空级铁砧

<img align="right" src="src/main/resources/icon.png" width="96" height="96" alt="航空级铁砧">

航空级铁砧（Aerospace-grade Anvil）让[铁砧工艺](https://github.com/Anvil-Dev/AnvilCraft)的机器在 [Sable](https://github.com/ryanhcode/sable) 的船上也能照常工作。

把砸石机搬上飞艇，原来的红石电路可以照搬。船匀速平飞时，给磁铁一个红石信号，铁砧落下来，正下方的圆石变成沙砾。撤掉信号，磁铁再把铁砧吸回去。

船转弯时，船头和船尾的运动方向不同。铁砧从哪儿松开，就继承那里的速度。要是甲板也歪了，记得给下坡那边多留几格。

普通铁砧、幻灵铁砧的虚影和巨型铁砧都能在移动的甲板上砸制。船上也可以搭加速环和偏转环。给环道通水限速时，算的是铁砧相对环道的速度。

## 安装

这个分支适用于 **Minecraft 1.21.1**，需要 NeoForge 21.1.241 或更新的 21.1 版本。客户端和服务端都要装航空级铁砧、铁砧工艺和 Sable。

- 铁砧工艺用 1.6 系列，最低 `1.6.1+build.3155`。更早的版本没有提供砸制需要的法向速度。
- Sable 用 2.0 系列，最低 `2.0.6`。
- 机械动力（Create）和航空学（Create Aeronautics）按需安装。

## 船靠岸以后

码头的输电杆能直接给船上的机器供电。两边的供电范围有重叠就会并网，船开远了再分开。也可以反过来，把发电机装在船上，靠岸给工厂供电。两艘船之间同样适用。

激光器和接收器也可以分开放。船转向时，光束会跟着发射器转，途中经过的另一艘船也能挡光。用透镜采矿时，收产物的箱子放在发射器后面。

船上的物品探测器能读到岸上的箱子，溜槽也能接住从另一艘船上掉下来的物品。斜着停船时，探测范围会跟着船一起转。

用建筑杖或结构扫描仪时，一次只能选同一艘船上的方块。想把船上的机器复制到码头，可以先存成蓝图，再上岸放置。

## 出远门之前

从船上的锻星砧虫洞出发，哪怕船开走了，星际回程门也能把你送回原船。原船暂时没加载时，得等它重新加载才能回来。

去月球或虚空星球得另想办法推进。那里的气压为零，螺旋桨没有推力。把引力源装在船头也没用，它能拉动附近的实体和其他船，拉不动自己所在的船。

## 从源码构建

用 JDK 21 运行 `./gradlew build`，Windows 下用 `.\gradlew.bat build`。模组在 `build/libs/` 里，文件名带 `-sources` 的是源码包。

本地默认生成 `aerospace-anvil-1.21.1-1.0+build.1.jar`。GitHub Actions 从第 7 次运行开始计为 `build.1`，推送、PR 和手动触发各占一个编号，重跑同一次构建沿用原编号。要在本地复现 `build.2`，运行 `./gradlew build -Pbuild_number=2`。

开发环境默认带机械动力和航空学，运行 `./gradlew runClient` 就能进游戏。依赖版本在 [libs.versions.toml](gradle/libs.versions.toml) 里。开发约定从 [AGENTS.md](AGENTS.md) 查起，分项规则在 [docs/rules](docs/rules)。

如果遇到铁砧砸偏、光束穿船之类的问题，欢迎[提 issue](https://github.com/WhereisFff/AerospaceAnvil/issues)。请带上模组版本，说说机器怎么摆、当时船往哪边动。能稳定复现的话，贴一份蓝图就更方便了。

构建脚本参考了[铁砧工艺附属模板](https://github.com/Anvil-Dev/AnvilCraftAddonTemplate)。Gradle Wrapper 和 `style.xml` 来自铁砧工艺。

源码采用 [LGPL-3.0-or-later](LICENSE)，美术资源见 [ASSETS_LICENSE](ASSETS_LICENSE)。
