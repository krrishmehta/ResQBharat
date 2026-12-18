package com.krinsa.resqbharat.manager;

import com.krinsa.resqbharat.models.Message;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

public class QueueMessageManager {
    private static final int MAX_SIZE = 300;
    private static final Queue<Message> messageQueue = new ConcurrentLinkedQueue<Message>();
    private static final AtomicInteger size = new AtomicInteger(0);

    public static void enqueue(Message message){
        messageQueue.offer(message);
        if(size.incrementAndGet() > MAX_SIZE){
            if(messageQueue.poll() != null) size.decrementAndGet();
        }
    }

    public static Message dequeue(){
        Message message = messageQueue.poll();
        if(message != null) size.decrementAndGet();
        return message;
    }

    public static boolean hasMessage(){ return !messageQueue.isEmpty(); }

    public static int queueCount(){ return messageQueue.size(); }

    public static void clearQueue(){ messageQueue.clear(); }
}
