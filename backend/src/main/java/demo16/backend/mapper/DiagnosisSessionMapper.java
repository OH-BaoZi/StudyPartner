package demo16.backend.mapper;

import demo16.backend.entity.DiagnosisSession;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DiagnosisSessionMapper {
    DiagnosisSession selectBySessionId(String sessionId);
    void insert(DiagnosisSession session);
    void update(DiagnosisSession session);
}
