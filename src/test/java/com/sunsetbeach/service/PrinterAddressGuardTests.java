package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.service.PrinterAddressGuard.RefusedHostException;
import java.io.IOException;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** What production allows a printer's address to be. The integration tests run with the relaxed switch on. */
class PrinterAddressGuardTests {

    private final PrinterAddressGuard strict = new PrinterAddressGuard(false, InetAddress::getAllByName, a -> a.getHostAddress().equals("172.18.0.2"));

    @Test
    void thePrivateRanges_areAccepted() {
        for (String host : new String[] {"192.168.1.50", "10.0.0.7", "172.16.0.9", "172.31.255.1", " 192.168.1.50 "}) {
            assertThat(strict.resolve(host)).as(host).isNotNull();
        }
    }

    @Test
    void thisServer_theMetadataAddress_multicast_andAnythingPublic_areRefused() {
        for (String host : new String[] {"127.0.0.1", "127.9.9.9", "localhost", "::1", "172.18.0.2"}) {
            assertThatThrownBy(() -> strict.resolve(host)).as(host).isInstanceOf(RefusedHostException.class).hasMessage(PrinterAddressGuard.OWN_ADDRESS);
        }
        for (String host : new String[] {"169.254.169.254", "0.0.0.0", "224.0.0.1", "8.8.8.8", "172.32.0.1", "192.169.1.1", "fd00::1", "fe80::1"}) {
            assertThatThrownBy(() -> strict.resolve(host)).as(host).isInstanceOf(RefusedHostException.class).hasMessage(PrinterAddressGuard.LAN_ONLY);
        }
        for (String host : new String[] {"", " ", null}) {
            assertThatThrownBy(() -> strict.resolve(host)).isInstanceOf(RefusedHostException.class).hasMessage(PrinterAddressGuard.NOT_RESOLVED);
        }
    }

    /** The containers beside this one share its Docker network; the hotel's own LAN, if this machine is on it, is not that. */
    @Test
    void theContainersBesideThisOne_areNotPrinters() throws Exception {
        InetAddress own = InetAddress.getByName("172.18.0.3");
        assertThat(PrinterAddressGuard.isContainerNeighbour(InetAddress.getByName("172.18.0.2"), own, 16)).isTrue();
        assertThat(PrinterAddressGuard.isContainerNeighbour(InetAddress.getByName("172.19.0.2"), own, 16)).isFalse();
        assertThat(PrinterAddressGuard.isContainerNeighbour(InetAddress.getByName("192.168.1.50"), InetAddress.getByName("192.168.1.7"), 24)).isFalse();
        assertThat(PrinterAddressGuard.isContainerNeighbour(InetAddress.getByName("10.10.10.2"), InetAddress.getByName("10.10.10.1"), 24)).isFalse();
    }

    /** A saved printer known by name keeps printing, also when the name has an IPv6 address beside the LAN one. */
    @Test
    void aName_isJudgedByItsAddresses_andThePrivateOneIsUsed() {
        PrinterAddressGuard byName = new PrinterAddressGuard(
                false, h -> new InetAddress[] {InetAddress.getByName("fe80::1"), InetAddress.getByName("192.168.1.60")}, a -> false);

        assertThat(byName.resolve("kitchen-printer.lan").getHostAddress()).isEqualTo("192.168.1.60");
    }

    @Test
    void theRelaxedSwitch_opensThisMachineOnly() {
        PrinterAddressGuard relaxed = new PrinterAddressGuard(true, InetAddress::getAllByName, a -> true);

        assertThat(relaxed.resolve("127.0.0.1")).isNotNull();
        assertThat(relaxed.resolve("172.17.0.1")).isNotNull();
        assertThatThrownBy(() -> relaxed.resolve("8.8.8.8")).isInstanceOf(RefusedHostException.class);
        assertThatThrownBy(() -> relaxed.resolve("169.254.169.254")).isInstanceOf(RefusedHostException.class);
    }

    /** The check is made for every job, so a name that starts pointing elsewhere stops there, with the reason on the job. */
    @Test
    void theClientAsksBeforeEveryConnection() {
        AtomicInteger asked = new AtomicInteger();
        PrinterClient client = new PrinterClient(200, new PrinterAddressGuard(false, h -> {
            asked.incrementAndGet();
            return new InetAddress[] {InetAddress.getByName("127.0.0.1")};
        }, a -> false));

        for (int i = 1; i <= 2; i++) {
            assertThatThrownBy(() -> client.send("printer.lan", 9100, new byte[] {1})).isInstanceOf(IOException.class).hasMessage(PrinterAddressGuard.OWN_ADDRESS);
            assertThat(asked.get()).isEqualTo(i);
        }
    }
}
