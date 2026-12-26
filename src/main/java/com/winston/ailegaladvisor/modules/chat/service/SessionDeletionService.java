package com.winston.ailegaladvisor.modules.chat.service;

import com.winston.ailegaladvisor.modules.file.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 删除会话并解绑材料。独立 bean，避免 {@link ChatService} 与 {@link FileService} 循环依赖。
 */
@Service
@RequiredArgsConstructor
public class SessionDeletionService {

    private final ChatService chatService;
    private final FileService fileService;

    @Transactional
    public void deleteSession(Long userId, Long sessionId) {
        chatService.deleteSession(userId, sessionId);
        fileService.unbindSession(sessionId);
    }
}
