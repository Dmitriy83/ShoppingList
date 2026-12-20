package com.RightDirection.ShoppingList.adapters;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.RightDirection.ShoppingList.R;
import com.RightDirection.ShoppingList.models.User;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.firebase.ui.database.FirebaseRecyclerAdapter;
import com.firebase.ui.database.FirebaseRecyclerOptions;
import com.google.firebase.database.DatabaseReference;

public class ListAdapterRecipients extends FirebaseRecyclerAdapter<User, ListAdapterRecipients.ViewHolder> {
    private final Context mContext;

    public ListAdapterRecipients(Context context, DatabaseReference friendsRef) {
        super(new FirebaseRecyclerOptions.Builder<User>()
                .setQuery(friendsRef, User.class)
                .build());
        mContext = context;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtName;
        final ImageView imgFriendPhoto;
        final RelativeLayout productRepresent;

        public ViewHolder(View rowView) {
            super(rowView);
            txtName = rowView.findViewById(R.id.txtName);
            imgFriendPhoto = rowView.findViewById(R.id.imgFriendPhoto);
            productRepresent = rowView.findViewById(R.id.itemRepresent);
            assert productRepresent != null;
            productRepresent.setTag(this);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item_choose_recipient, parent, false);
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
                .into(viewHolder.imgFriendPhoto);
        viewHolder.productRepresent.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ListAdapterRecipients.ViewHolder holder = (ListAdapterRecipients.ViewHolder) view.getTag();
                int adapterPos = holder.getBindingAdapterPosition();
                if (adapterPos == RecyclerView.NO_POSITION) return;
                String chosenKey = getRef(adapterPos).getKey();
                try {
                    IOnRecipientChosenListener onRecipientChosenListener = (IOnRecipientChosenListener) mContext;
                    onRecipientChosenListener.onRecipientChosen(chosenKey);
                } catch (ClassCastException e) {
                    throw new ClassCastException(mContext.toString() + " должна поддерживать итерфейс IOnNewItemAddedListener");
                }
            }
        });
    }

    public interface IOnRecipientChosenListener {
        void onRecipientChosen(String key);
    }
}
