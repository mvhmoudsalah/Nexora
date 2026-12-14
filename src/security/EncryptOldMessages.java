package security;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import database.Sql;

/** Run ONCE, after backing up the database, to encrypt messages saved before encryption was added. */
public final class EncryptOldMessages {

    private EncryptOldMessages() { }

    public static void main(String[] args) throws SQLException {
        MessageCrypto.key();                                    // fail before touching any data
        int total = Sql.inTransaction(EncryptOldMessages::run);
        System.out.println("Encrypted " + total + " old messages.");
    }

    private static int run(Connection c) throws SQLException {
        int count = 0;
        try (PreparedStatement select = c.prepareStatement(
                     "SELECT id, conversation_id, sender_id, content FROM messages "
                     + "WHERE content NOT LIKE 'enc:v1:%' FOR UPDATE");
             PreparedStatement update = c.prepareStatement("UPDATE messages SET content = ? WHERE id = ?");
             ResultSet rs = select.executeQuery()) {
            while (rs.next()) {
                update.setString(1, MessageCrypto.encrypt(rs.getString(4), rs.getInt(2), rs.getInt(3)));
                update.setInt(2, rs.getInt(1));
                update.executeUpdate();
                count++;
            }
        }
        return count;
    }
}