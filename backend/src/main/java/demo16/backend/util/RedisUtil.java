package demo16.backend.util;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class RedisUtil {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    //存入数据，自定义国旗时间
    public void set(String key, Object value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }
    //存入数据，默认30分钟过期
    public void set(String key, Object value) {
        set(key, value, 30, TimeUnit.MINUTES);
    }
    //根据key获取数据
    public Object get(String key) {
        return redisTemplate.opsForValue().get(key);
    }
    //根据key删除数据
    public Boolean delete(String key) {
        return redisTemplate.delete(key);
    }
    //检查key是否存在
    public Boolean hasKey(String key) {
        return redisTemplate.hasKey(key);
    }
    //修改已村子啊key的过期时间
    public Boolean expire(String key, long timeout, TimeUnit unit) {
        return redisTemplate.expire(key, timeout, unit);
    }
    //查询剩余过期时间
    public Long getExpire(String key, TimeUnit unit) {
        return redisTemplate.getExpire(key, unit);
    }
}