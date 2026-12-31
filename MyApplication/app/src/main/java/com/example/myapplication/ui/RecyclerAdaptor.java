package com.example.myapplication.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;

import java.util.List;

public class RecyclerAdaptor extends RecyclerView.Adapter<RecyclerAdaptor.MyViewHolder>{
    private List<String> termList;

    // Constructor
    public RecyclerAdaptor(List<String> termList) {
        this.termList = termList;
    }

    @NonNull
    @Override
    public MyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.recycler_line, parent, false);
        return new MyViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MyViewHolder holder, int position) {
        String termLine = termList.get(position);
        holder.line.setText(termLine);
    }

    @Override
    public int getItemCount() {
        return termList.size();
    }

    // Replace the entire dataset (still reuses the same adapter)
    public void setItems(List<String> newItems) {
        termList.clear();
        termList.addAll(newItems);
        notifyDataSetChanged();
    }

    // Insert one item
    public void addItem(String item) {
        termList.add(item);
        notifyItemInserted(termList.size() - 1);
    }

    // Update one item
    public void updateItem(int position, String item) {
        termList.set(position, item);
        notifyItemChanged(position);
    }

    // Remove one item
    public void removeItem(int position) {
        termList.remove(position);
        notifyItemRemoved(position);
    }


    // ViewHolder class
    static class MyViewHolder extends RecyclerView.ViewHolder {
        TextView line;

        public MyViewHolder(@NonNull View itemView) {

            super(itemView);

            line = itemView.findViewById(R.id.textView);
        }
    }
}
