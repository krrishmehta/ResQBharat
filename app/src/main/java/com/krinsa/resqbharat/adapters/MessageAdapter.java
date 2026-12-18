package com.krinsa.resqbharat.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.krinsa.resqbharat.R;
import com.krinsa.resqbharat.models.Message;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MessageAdapter extends ListAdapter<Message, RecyclerView.ViewHolder> {
    private final static int TYPE_SENT = 1;
    private final static int TYPE_RECEIVED = 2;

    public MessageAdapter() {
        super(new MessageDiffCallback());
    }

    @Override
    public int getItemViewType(int position){
        Message message = getItem(position);
        return message.isSentByMe() ? TYPE_SENT : TYPE_RECEIVED;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if(viewType == TYPE_SENT){
            View view = inflater.inflate(R.layout.item_message_sent, parent, false);
            return new SentViewHolder(view);
        }

        View view = inflater.inflate(R.layout.item_message_receive, parent, false);
        return new ReceivedViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Message message = getItem(position);
        if(holder instanceof SentViewHolder){
            ((SentViewHolder) holder).bind(message);
        } else if(holder instanceof ReceivedViewHolder){
            ((ReceivedViewHolder) holder).bind(message);
        }
    }

    private String formatTime(long timestamp){
        SimpleDateFormat format = new SimpleDateFormat("hh:mm a", Locale.getDefault());
        return format.format(new Date(timestamp));
    }

    //Sender View Holder
    class SentViewHolder extends RecyclerView.ViewHolder{
        TextView tvSentMessage, tvSentTime;

        public SentViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSentMessage = itemView.findViewById(R.id.tvSentMessage);
            tvSentTime = itemView.findViewById(R.id.tvSentTime);
        }

        void bind(Message message){
            tvSentMessage.setText(message.getMessage());
            tvSentTime.setText(formatTime(message.getTimeStamp()));
        }
    }

    //Receiver View Holder
    class ReceivedViewHolder extends RecyclerView.ViewHolder{
        TextView tvReceiveMessage, tvReceiveTime, tvReceiveUser;
        public ReceivedViewHolder(@NonNull View itemView) {
            super(itemView);
            tvReceiveMessage = itemView.findViewById(R.id.tvReceiveMessage);
            tvReceiveTime = itemView.findViewById(R.id.tvReceiveTime);
            tvReceiveUser = itemView.findViewById(R.id.tvReceiveUsername);
        }

        void bind(Message message){
            tvReceiveUser.setText(message.getUsername());
            tvReceiveMessage.setText(message.getMessage());
            tvReceiveTime.setText(formatTime(message.getTimeStamp()));
        }
    }
}
