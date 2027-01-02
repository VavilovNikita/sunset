package com.sunsetbeach.service;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Where a print job may be sent. An admin types a host and the server then opens a connection to it and writes bytes, so
 * the host has to be a device on the hotel's own network: a private IPv4 address (10/8, 172.16/12, 192.168/16) that is
 * not this server itself and not one of the containers beside it (a network in 172.16/12 that this machine is on is
 * Docker's; the database listens there). Loopback, link-local (169.254/16 - cloud metadata), multicast, IPv6 and public addresses are
 * refused. Unlike lighting ({@code LanAddressGuard}) no list of networks is required - printers were in use long before
 * this check and must keep printing after an update without a new setting - and a name that resolves to several addresses
 * is accepted when one of them is allowed; the connection goes to exactly that one.
 *
 * <p>Asked when the host is saved and again before every connection ({@link PrinterClient}), which then connects to the
 * address checked, not to the name: a DNS answer that changes in between changes nothing.
 */
@Component
public class PrinterAddressGuard {

    /** Worded for the admin who typed the host; also a failed print job's {@code lastError}. */
    static class RefusedHostException extends RuntimeException {
        RefusedHostException(String message) {
            super(message);
        }
    }

    /** Test seam: turns a host into addresses (DNS). */
    @FunctionalInterface
    interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    static final String LAN_ONLY = "The printer's address must be on the hotel network (10.x.x.x, 172.16-31.x.x or 192.168.x.x)";
    static final String OWN_ADDRESS = "This is the server's own address, not a printer's";
    static final String NOT_RESOLVED = "The printer's address does not resolve";

    private final boolean allowLocalAddresses;
    private final Resolver resolver;
    private final Predicate<InetAddress> isOwnAddress;

    @Autowired
    public PrinterAddressGuard(@Value("${app.printing.allow-local-addresses:false}") boolean allowLocalAddresses) {
        this(allowLocalAddresses, InetAddress::getAllByName, PrinterAddressGuard::belongsToThisMachine);
    }

    PrinterAddressGuard(boolean allowLocalAddresses, Resolver resolver, Predicate<InetAddress> isOwnAddress) {
        this.allowLocalAddresses = allowLocalAddresses;
        this.resolver = resolver;
        this.isOwnAddress = isOwnAddress;
    }

    /** The address to connect to, or {@link RefusedHostException}. */
    InetAddress resolve(String host) {
        InetAddress[] addresses;
        try {
            addresses = host == null || host.isBlank() ? null : resolver.resolve(host.trim());
        } catch (UnknownHostException | RuntimeException e) {
            addresses = null;
        }
        if (addresses == null || addresses.length == 0) {
            throw new RefusedHostException(NOT_RESOLVED);
        }
        String refusal = null;
        for (InetAddress address : addresses) {
            String why = refusal(address);
            if (why == null) {
                return address;
            }
            refusal = refusal == null ? why : refusal;
        }
        throw new RefusedHostException(refusal);
    }

    private String refusal(InetAddress address) {
        if (address.isLoopbackAddress()) {
            return allowLocalAddresses ? null : OWN_ADDRESS;
        }
        if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) {
            return LAN_ONLY;
        }
        return !allowLocalAddresses && isOwnAddress.test(address) ? OWN_ADDRESS : null;
    }

    private static boolean belongsToThisMachine(InetAddress address) {
        try {
            if (NetworkInterface.getByInetAddress(address) != null) {
                return true;
            }
            for (NetworkInterface own : java.util.Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InterfaceAddress at : own.getInterfaceAddresses()) {
                    if (isContainerNeighbour(address, at.getAddress(), at.getNetworkPrefixLength())) {
                        return true;
                    }
                }
            }
            return false;
        } catch (SocketException e) {
            return true; // cannot tell - refuse rather than allow
        }
    }

    /** Same subnet as one of our interfaces, inside 172.16/12. A 10.x or 192.168.x network of ours may be the hotel's own, printers included. */
    static boolean isContainerNeighbour(InetAddress address, InetAddress own, int prefixLength) {
        if (!(address instanceof Inet4Address) || !(own instanceof Inet4Address) || prefixLength <= 0) {
            return false;
        }
        int a = java.nio.ByteBuffer.wrap(address.getAddress()).getInt();
        int b = java.nio.ByteBuffer.wrap(own.getAddress()).getInt();
        int mask = -1 << (32 - prefixLength);
        return (b & 0xFFF00000) == 0xAC100000 && (a & mask) == (b & mask);
    }
}
