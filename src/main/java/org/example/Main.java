package org.example;

import org.bitcoinj.base.*;
import org.bitcoinj.core.*;
import org.bitcoinj.net.discovery.DnsDiscovery;
import org.bitcoinj.store.BlockStore;
import org.bitcoinj.store.BlockStoreException;
import org.bitcoinj.store.MemoryBlockStore;
import org.bitcoinj.wallet.DeterministicSeed;
import org.bitcoinj.wallet.SendRequest;
import org.bitcoinj.wallet.UnreadableWalletException;
import org.bitcoinj.wallet.Wallet;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.Scanner;

public class Main {

    public static void main(String... args) throws IOException, UnreadableWalletException, InsufficientMoneyException {
        System.out.println("========================");
        System.out.println("Welcome to Hodlj wallet!");

        Scanner scanner = new Scanner(System.in);
        var network = BitcoinNetwork.TESTNET;
        var params = NetworkParameters.of(network);
        Wallet wallet = loadWallet();
        new Thread(() -> {
            connectWalletToPeer(params, Optional.of(wallet));
        });

        boolean exit = false;

        System.out.println();
        System.out.println("Type 'h' to view available commands.");
        while (!exit) {
            System.out.print("\nEnter your command: ");
            String input = scanner.nextLine().trim();

            switch (input.toLowerCase()) {
                case "h":
                    showHelp();
                    break;
                case "c":
                    createWallet(network, scanner);
                    break;
                case "s":
                    send(wallet, scanner);
                    break;
                case "q":
                    System.out.println("Exiting the application. Goodbye!");
                    exit = true;
                    break;
                default:
                    System.out.println("Unknown command. Type 'help' for a list of commands.");
            }
        }

        scanner.close();
    }

    private static void showHelp() {
        System.out.println("\nAvailable Commands:");
        System.out.println(" - h   : Show available commands.");
        System.out.println(" - c   : Create a new wallet.");
        System.out.println(" - s   : Send bitcoin");
        System.out.println(" - q   : Exit the application.");
    }

    private static void createWallet(Network network, Scanner scanner) throws IOException {
        System.out.print("Enter passphrase: ");
        var passphrase = scanner.nextLine();
        Wallet wallet = Wallet.createDeterministic(network, ScriptType.P2PKH);
        wallet.encrypt(passphrase);
        File walletFile = new File("hodlj.dat");
        wallet.saveToFile(walletFile);
    }

    private static Wallet loadWallet() throws UnreadableWalletException {
        System.out.println("Loading wallet...");
        File walletFile = new File("hodlj.dat");
        Wallet wallet = Wallet.loadFromFile(walletFile);
        System.out.println("Address: " + wallet.currentReceiveAddress().toString());
        System.out.println("Balance: " + wallet.getBalance().toFriendlyString());
        System.out.println("Public Key: " + wallet.findKeyFromAddress(wallet.currentReceiveAddress()).getPublicKeyAsHex());
        return wallet;
    }

    private static Wallet loadUsingSeed(Network network, String seedWord, String passphrase) {
        DeterministicSeed seed = DeterministicSeed.ofMnemonic(seedWord, passphrase);
        return Wallet.fromSeed(network, seed, ScriptType.P2PKH);
    }

    private static void connectWalletToPeer(NetworkParameters params, Optional<Wallet> maybeWallet) {
        var wallet = maybeWallet.orElseThrow(() -> new IllegalArgumentException("Wallet must be provided."));
        BlockStore blockStore = new MemoryBlockStore(Block.createGenesis(Instant.now(), 1));
        BlockChain chain = null;
        try {
            chain = new BlockChain(params, wallet, blockStore);
        } catch (BlockStoreException e) {
            throw new RuntimeException(e);
        }
        PeerGroup peerGroup = new PeerGroup(params, chain);
        peerGroup.addPeerDiscovery(new DnsDiscovery(params));
        peerGroup.addWallet(wallet);
        peerGroup.start();
        peerGroup.downloadBlockChain();

        wallet
                .addCoinsReceivedEventListener((w, tx, prevBalance, newBalance) -> {
                    System.out.println("Received tx for " + tx.getValueSentToMe(w));
                    System.out.println("New balance: " + newBalance.toFriendlyString());
                });
    }

    private static Wallet.SendResult send(Wallet wallet, Scanner scanner) throws InsufficientMoneyException {
        var receiveAddress = scanner.nextLine();
        var value = scanner.nextLine();
        Coin bitcoinvalue = Coin.valueOf(Long.parseLong(value));
        final Coin amountToSend = bitcoinvalue.subtract(Transaction.REFERENCE_DEFAULT_MIN_TX_FEE);
        var request = SendRequest.to(Address.fromString(wallet.getParams(), receiveAddress), amountToSend);
        return wallet
                .sendCoins(request);
    }
}


