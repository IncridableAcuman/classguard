/** Prints the password hash of the server for the password on standard input (LAN test accounts only). */
public class HashPassword {
    public static void main(String[] args) throws Exception {
        String password = new String(System.in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
        System.out.println(new uz.classguard.identity.internal.password.PasswordHashing().hash(password));
    }
}
