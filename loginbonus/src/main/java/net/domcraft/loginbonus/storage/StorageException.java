package net.domcraft.loginbonus.storage;

/** 保存先に触れなかった。呼び出し側は「受け取り済みにしない」で扱う。 */
public class StorageException extends Exception {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
