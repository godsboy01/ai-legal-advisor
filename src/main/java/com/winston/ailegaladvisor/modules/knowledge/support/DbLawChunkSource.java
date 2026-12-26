package com.winston.ailegaladvisor.modules.knowledge.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.winston.ailegaladvisor.integration.rag.LawChunkSnapshot;
import com.winston.ailegaladvisor.integration.rag.LawChunkSource;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import com.winston.ailegaladvisor.modules.knowledge.mapper.LawChunkMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class DbLawChunkSource implements LawChunkSource {

    private final LawChunkMapper lawChunkMapper;

    @Override
    public List<LawChunkSnapshot> loadActive() {
        return lawChunkMapper.selectList(new LambdaQueryWrapper<LawChunkRecord>()
                        .eq(LawChunkRecord::getStatus, "ACTIVE")
                        .orderByAsc(LawChunkRecord::getId))
                .stream()
                .map(DbLawChunkSource::toSnapshot)
                .toList();
    }

    public static LawChunkSnapshot toSnapshot(LawChunkRecord row) {
        LawChunkSnapshot snapshot = new LawChunkSnapshot();
        snapshot.setId(row.getId());
        snapshot.setDocumentId(row.getDocumentId());
        snapshot.setChunkIndex(row.getChunkIndex());
        snapshot.setTitle(row.getTitle());
        snapshot.setSource(row.getSource());
        snapshot.setContent(row.getContent());
        snapshot.setArticleNo(row.getArticleNo());
        snapshot.setChapterPath(row.getChapterPath());
        snapshot.setChunkKind(row.getChunkKind());
        return snapshot;
    }
}
