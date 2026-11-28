package campus_lostlink.model;

import jakarta.persistence.*;

/**
 * JPA Entity representing a registered Google account user in Campus LostLink.
 *
 * OOP Principle: Encapsulation — stores the user's Google email, display name,
 * and persistent session token with private fields and public accessors.
 */
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userId;

    @Column(nullable = false, unique = true, length = 180)
    private String email;

    @Column(nullable = false, length = 120)
    private String displayName;

    @Column(length = 500)
    private String pictureUrl;

    @Column(nullable = false, unique = true, length = 128)
    private String sessionToken;

    protected UserAccount() {
    }

    public UserAccount(String email, String displayName, String pictureUrl, String sessionToken) {
        this.email = email;
        this.displayName = displayName;
        this.pictureUrl = pictureUrl;
        this.sessionToken = sessionToken;
    }

    public Long getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPictureUrl() {
        return pictureUrl;
    }

    public void setPictureUrl(String pictureUrl) {
        this.pictureUrl = pictureUrl;
    }

    public String getSessionToken() {
        return sessionToken;
    }

    public void setSessionToken(String sessionToken) {
        this.sessionToken = sessionToken;
    }
}
