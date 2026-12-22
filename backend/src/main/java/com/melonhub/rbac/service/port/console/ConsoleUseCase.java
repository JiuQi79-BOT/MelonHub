package com.melonhub.rbac.service.port.console;

import com.melonhub.rbac.service.port.common.Visibility;
import java.util.Map;

/**
 * 控制台全局搜索与降级容错系统状态看板用例端口。
 */
public interface ConsoleUseCase {
    Map<String, Object> search(String keyword, Visibility visible);

    Map<String, Object> status(Visibility visible);

    /** search 的类型化入口，旧客户端沿用原签名。 */
    record ConsoleCommand(String keyword, Visibility visible) {}
    record ConsoleResult(Map<String, Object> value) {}

    default ConsoleResult execute(ConsoleCommand command) {
        return new ConsoleResult(search(command.keyword(), command.visible()));
    }
}
