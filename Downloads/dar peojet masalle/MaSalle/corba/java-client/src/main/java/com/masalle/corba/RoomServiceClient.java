package com.masalle.corba;

import MaSalleCORBA.RoomService;
import MaSalleCORBA.RoomServiceHelper;
import org.omg.CORBA.ORB;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Client CORBA Java (JDK 8 + ORB compatible IIOP, ex. JacORB 3.9).
 *
 * <p>Le client ne contient aucune logique metier : il appelle le skeleton
 * Python {@code RoomServicePOA} via ORB/IIOP. L'adresse peut venir de JNDI
 * LDAP (propriete masalle.corba.url / env MASALLE_CORBA_URL), d'une reference
 * {@code corbaloc::...} ou d'un fichier IOR (MASALLE_CORBA_IOR_FILE).
 */
public final class RoomServiceClient {

    private RoomServiceClient() {
    }

    public static void main(String[] args) throws Exception {
        ORB orb = ORB.init(args, null);
        RoomService service = RoomServiceHelper.narrow(orb.string_to_object(objectReference()));

        int roomId = Integer.parseInt(env("MASALLE_CORBA_ROOM_ID", "1"));
        String startDate = env("MASALLE_CORBA_START_DATE", "2030-05-03");
        String endDate = env("MASALLE_CORBA_END_DATE", startDate);

        System.out.println("checkAvailability="
                + service.checkAvailability(roomId, startDate, endDate));
        System.out.println("getServerStatus=" + service.getServerStatus());
    }

    private static String objectReference() throws Exception {
        String iorFile = env("MASALLE_CORBA_IOR_FILE", "");
        if (!iorFile.trim().isEmpty()) {
            return new String(Files.readAllBytes(Paths.get(iorFile)), StandardCharsets.UTF_8).trim();
        }
        // Priorite : propriete posee par JNDI > environnement > corbaloc local.
        String fromJndi = System.getProperty("masalle.corba.url");
        if (fromJndi != null && !fromJndi.trim().isEmpty()) {
            return fromJndi.trim();
        }
        return env("MASALLE_CORBA_URL", "corbaloc::localhost:2809/%FFMaSallePoa%00RoomService");
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.trim().isEmpty() ? defaultValue : value.trim();
    }
}
