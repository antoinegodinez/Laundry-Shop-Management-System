package com.lsms.users;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The only code that reads or writes the Firestore "users" collection. */
@Repository
public class UserRepository {
    static final String COLLECTION = "users";
    private final FirestoreProvider fs;

    public UserRepository(FirestoreProvider fs) {
        this.fs = fs;
    }

    private CollectionReference col() {
        return fs.db().collection(COLLECTION);
    }

    public Optional<StaffUser> findById(String id) {
        DocumentSnapshot d = fs.await(col().document(id).get());
        return d.exists() ? Optional.of(StaffUser.from(d)) : Optional.empty();
    }

    public Optional<StaffUser> findByUsername(String username) {
        QuerySnapshot q = fs.await(col().whereEqualTo("username", username.trim().toLowerCase()).limit(1).get());
        return q.isEmpty() ? Optional.empty() : Optional.of(StaffUser.from(q.getDocuments().get(0)));
    }

    public List<StaffUser> findAll() {
        return fs.await(col().get()).getDocuments().stream().map(StaffUser::from)
                .sorted(Comparator.comparing(StaffUser::username)).toList();
    }

    public String create(Map<String, Object> data) {
        var ref = col().document();
        fs.await(ref.set(data));
        return ref.getId();
    }

    public void update(String id, Map<String, Object> changes) {
        fs.await(col().document(id).update(changes));
    }
}
