package demo16.backend.service.cache;

import demo16.backend.entity.ChatHistory;
import demo16.backend.mapper.ChatHistoryMapper;
import demo16.backend.util.RedisUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class ChatHistoryCacheService {

    private static final String CACHE_PREFIX = "chat_history";
    private static final long CACHE_EXPIRE_MINUTES = 60;

    @Autowired
    private ChatHistoryMapper chatHistoryMapper;

    @Autowired
    private RedisUtil redisUtil;

    //获取会话历史
    @SuppressWarnings("unchecked")//告诉容器不需要检查 类型非安全转换
    public List<ChatHistory> getChatHistoryWithCache(String sessionId) {
        String cachekey = CACHE_PREFIX + sessionId;
        //先查redis
        Object cached = redisUtil.get(cachekey);
        if (cached != null && cached instanceof List) {
            log.debug("redis命中，聊天记录：{}",sessionId);
            return (List<ChatHistory>) cached;
        }
        //redis未命中查询 mysql
        log.debug("redis未命中,从mysql中查询聊天历史:{}",sessionId);
        List<ChatHistory> history = chatHistoryMapper.selectBySessionId(sessionId);
        
        //写入缓存
        if (history != null && !history.isEmpty()) {
            redisUtil.set(cachekey, history, CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
            log.debug("已将聊天历史写入缓存: sessionId={}, count={}", sessionId, history.size());
        }
        
        return history != null ? history : new ArrayList<>();
    }

    //清除缓存
    public void evictChatHistory(String sessionId) {
        String cachekey = CACHE_PREFIX + sessionId;
        redisUtil.delete(cachekey);
        log.info("清除缓存，聊天历史：{}",sessionId);
    }

    //保存消息后清除缓存
    public void invalidateAfterSave(String sessionId) {
        evictChatHistory(sessionId);
    }
}
