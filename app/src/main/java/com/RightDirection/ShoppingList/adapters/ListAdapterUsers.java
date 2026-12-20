package com.RightDirection.ShoppingList.adapters;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.models.User;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.firebase.ui.database.FirebaseRecyclerAdapter;
import com.firebase.ui.database.FirebaseRecyclerOptions;
import com.google.firebase.database.DatabaseReference;

public class ListAdapterUsers extends FirebaseRecyclerAdapter<User, ListAdapterUsers.ViewHolder> {
    private final Context mContext;

    public ListAdapterUsers(Context context, DatabaseReference tableRef) {
        super(new FirebaseRecyclerOptions.Builder<User>()
                .setQuery(tableRef, User.class)
                .build());
        mContext = context;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        public final TextView txtName;
        final ImageView imgUserPhoto;
        public final ImageView imgDelete;

        public ViewHolder(View rowView) {
            super(rowView);

            txtName = rowView.findViewById(R.id.txtName);
            imgUserPhoto = rowView.findViewById(R.id.imgFriendPhoto);
            imgDelete = rowView.findViewById(R.id.imgDelete);
            imgDelete.setTag(this);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item_users, parent, false);
        return new ViewHolder(view);
    }

    @Override
    protected void onBindViewHolder(@NonNull ViewHolder viewHolder, int position, @NonNull User friend) {
        viewHolder.txtName.setText(friend.getName());
        Glide.with(mContext)
                .load(friend.getPhotoUrl())
                .apply(new RequestOptions()
                        .placeholder(R.drawable.ic_person_outline)
                        .fitCenter()
                        .dontAnimate()
                        .dontTransform())
                .into(viewHolder.imgUserPhoto);

        viewHolder.imgDelete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ViewHolder holder = (ViewHolder) view.getTag();
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos != RecyclerView.NO_POSITION) {
                    getRef(adapterPos).removeValue();
                }
            }
        });
    }
}
