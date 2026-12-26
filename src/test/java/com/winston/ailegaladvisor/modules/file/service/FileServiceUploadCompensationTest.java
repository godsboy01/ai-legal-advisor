package com.winston.ailegaladvisor.modules.file.service;

import com.winston.ailegaladvisor.integration.storage.FileStorage;
import com.winston.ailegaladvisor.integration.storage.StorageProperties;
import com.winston.ailegaladvisor.integration.storage.StoredObject;
import com.winston.ailegaladvisor.modules.chat.service.ChatService;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import com.winston.ailegaladvisor.modules.file.mapper.UserFileMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileServiceUploadCompensationTest {

    @Mock
    private UserFileMapper userFileMapper;
    @Mock
    private FileStorage fileStorage;
    @Mock
    private ChatService chatService;

    private FileService fileService;

    @BeforeEach
    void setUp() {
        fileService = new FileService(userFileMapper, fileStorage, new StorageProperties(), chatService);
    }

    @Test
    void insertFailureDeletesStoredObject() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "note.txt", "text/plain", "hello".getBytes());
        when(fileStorage.store(any(InputStream.class), any(), any()))
                .thenReturn(new StoredObject("2026/12/note.txt", 5));
        doThrow(new RuntimeException("db down")).when(userFileMapper).insert(any(UserFile.class));

        assertThrows(RuntimeException.class, () -> fileService.upload(1L, file, null));

        verify(fileStorage).delete("2026/12/note.txt");
    }
}
