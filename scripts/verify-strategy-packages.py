"""核对 Maven 单策略包的实际内容，可在完成三个 profile 的 package 后执行。"""
from pathlib import Path
from zipfile import ZipFile

TARGET = Path(__file__).resolve().parents[1] / "backend" / "target"
STRATEGIES = ("structured", "ddd", "fullpower")
CLASSES = "BOOT-INF/classes/"
SERVICE = CLASSES + "com/melonhub/rbac/service/"


def verify(path: Path, mode: str) -> None:
    with ZipFile(path) as jar:
        entries = jar.namelist()
        classes = [name for name in entries if name.startswith(SERVICE) and name.endswith(".class")]
        modes = {s for s in STRATEGIES if any(name.startswith(SERVICE + s + "/") for name in classes)}
        if modes != {mode}:
            raise ValueError(f"{path} 实际策略为 {sorted(modes)}")
        config = jar.read(CLASSES + "application.yml").decode("utf-8")
        if "MELONHUB_BACKEND_STRATEGY:" + mode + "}" not in config:
            raise ValueError(f"{path} 默认启动策略不匹配")
        for component in (
            "BOOT-INF/lib/spring-webflux-",
            "BOOT-INF/lib/spring-data-r2dbc-",
            "BOOT-INF/lib/r2dbc-mysql-",
            CLASSES + "com/melonhub/rbac/config/ReactiveRoutes.class",
            SERVICE + "port/identity/ReactiveIdentityUseCase.class",
        ):
            if any(name.startswith(component) for name in entries) != (mode == "fullpower"):
                raise ValueError(f"{path} 响应式组件装配错误 {component}")
        for name in entries:
            if name.startswith(CLASSES) and name.endswith(".class"):
                bytecode = jar.read(name)
                for other in set(STRATEGIES) - {mode}:
                    foreign = f"com/melonhub/rbac/service/{other}/"
                    if foreign.encode() in bytecode or foreign.replace("/", ".").encode() in bytecode:
                        raise ValueError(f"{name} 引用了 {other}")
        print(f"{mode} OK  {path.name}")


if __name__ == "__main__":
    for strategy in STRATEGIES:
        (package,) = (TARGET / strategy).glob("rbac-service-*.jar")
        verify(package, strategy)
