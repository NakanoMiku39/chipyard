# XiangShan 单核 Linux 平台接入

当前阶段补齐硬件接口与设备树，不包含 OpenSBI、Linux 或 initramfs 镜像。
UART 轮询、PLIC M/S 模式及 CLINT 中断测试已通过用户运行的仿真。
Linux 启动尚未验证通过；定向测试不覆盖全部一致性事务。

## 固定的平台约定

使用香山 `MinimalConfig` 生成的单 hart 0 黑盒，复位地址为 `0x80000000`。
L1 DCache 通过五通道 TileLink 接入 sbus，ICache、PTW 和 MMIO 通过
`other` 的 A/D 通道接入。保留原有缓存一致性通路和直接加载 DRAM 的方式。

| 设备 | 基地址 | 大小 |
| --- | --- | --- |
| 错误设备 | `0x00003000` | 4 KiB |
| CLINT | `0x02000000` | 64 KiB |
| PLIC | `0x0c000000` | 4 MiB |
| SiFive UART | `0x10020000` | 4 KiB |
| DRAM | `0x80000000` | 256 MiB |

CLINT、PLIC 和 UART 的 MMIO 范围必须同时出现在香山 `otherPort`、
香山 PMA 和 Chipyard 黑盒的 `otherNode.visibility` 中。
PMA 将这三个范围设为可读写、不可执行、不可缓存且不支持原子操作。
错误设备仍保留原有行为，不在本阶段修改其 PMA 权限。

CLINT、PLIC 和香山使用 sbus 时钟；UART 使用原有 pbus 时钟及中断总线。
当前 `AbstractConfig` 将这些总线时钟合并到同一个 uncore 时钟组。
若之后改为独立时钟域，必须同步修改总线和中断跨时钟连接。

## 中断与设备树

| 来源 | 香山输入 | CPU 中断编号 |
| --- | --- | --- |
| CLINT MSIP | `io_msip` | 3 |
| CLINT MTIP | `io_mtip` | 7 |
| PLIC context 0 | `io_meip` | 11 |
| PLIC context 1 | `io_seip` | 9 |

`PLICParams.maxHarts = 2` 在这里表示两个中断上下文，不是两个物理核心。
PLIC context 的顺序同时决定 MMIO 布局和设备树 `interrupts-extended`。
UART 中断经 Chipyard 的 interrupt bus 接入 PLIC，设备中断号由资源绑定生成，
不要在软件中猜测编号。

`XiangShanDevices.scala` 补充 `cpu@0` 和 CPU interrupt-controller。
Chipyard 原有的 `CanHaveChosenInDTS` 生成指向 UART 的 `chosen.stdout-path`，
黑盒不再重复定义该属性。UART 波特率由当前配置设为 115200。
UART 自身生成 `serial0` 别名、寄存器、时钟和 PLIC 中断描述。
CLINT 的 `interrupts-extended` 指向 CPU 中断 3、7；PLIC 指向 11、9。

设备树只声明首轮 Linux 启动使用的 `rv64imafdc_zicsr_zifencei` 基线，
并声明当前 MinimalConfig 支持的 Sv48。它不是香山完整扩展能力的清单；
暂不向 Linux 宣告 V/H 等额外扩展，也未关闭硬件中的这些扩展。
使用其他香山配置时，必须重新核对该描述和黑盒端口参数。

## 重生成与编译顺序

1. 重新生成香山完整 RTL：新增端口为 `io_meip` 和 `io_seip`，PMA 和
   MMIO 地址译码也已改变，不能只手动补两个 SV 端口。
2. 更新 Chipyard 的整套黑盒 SV 资源及 `vsrc/filelist.f`。
3. 在 Chipyard 下执行 `make -C sims/verilator CONFIG=XiangShanConfig`。
4. 查看新生成的 DTS，确认 CPU、CLINT、PLIC、UART、中断关联和控制台均存在。

DTB 必须来自更新后的平台描述。以前的 DTS 没有 CPU 节点，不能直接用于 Linux。
本阶段继续保留 `+no_hart0_msip`，固件直接从 DRAM 启动，不依赖 TSI 唤醒。

## 后续启动阶段

下一阶段先准备 OpenSBI 和正确的 DTB，以出现固件启动日志为检查点，随后
加载 Linux 和内置 initramfs，以进入单核 BusyBox shell 为目标。
还需确定固件、内核和 DTB 的内存布局，满足内核对齐、固件保留区及
启动寄存器约定，并核对现有 FESVR 加载流程对固件 ELF 的要求。
本次没有更换 BootROM，没有接入块设备，也没有生成 Linux 启动镜像。
