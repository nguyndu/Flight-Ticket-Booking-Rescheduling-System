package dsa;

import models.Flight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class FlightAVLTree {

    private static class Node {
        Flight flight;
        Node left;
        Node right;
        int height;

        Node(Flight flight) {
            this.flight = flight;
            this.height = 1;
        }
    }

    private static final Comparator<Flight> BY_TIME = (a, b) -> {
        int cmp = Long.compare(a.getDepartureTime(), b.getDepartureTime());
        return cmp != 0 ? cmp : a.getFlightId().compareToIgnoreCase(b.getFlightId());
    };

    private static final Comparator<Flight> BY_ID = (a, b) ->
            a.getFlightId().compareToIgnoreCase(b.getFlightId());

    private Node byTimeRoot;
    private Node byIdRoot;
    private int size;
    private int rotationCount;

    public boolean insert(Flight flight) {
        if (flight == null || searchById(flight.getFlightId()) != null) {
            return false;
        }
        byTimeRoot = insertNode(byTimeRoot, flight, BY_TIME);
        byIdRoot = insertNode(byIdRoot, flight, BY_ID);
        size++;
        return true;
    }

    public boolean delete(String flightId) {
        Flight target = searchById(flightId);
        if (target == null) {
            return false;
        }
        byTimeRoot = deleteNode(byTimeRoot, target, BY_TIME);
        byIdRoot = deleteNode(byIdRoot, target, BY_ID);
        size--;
        return true;
    }

    public Flight searchById(String flightId) {
        if (flightId == null || flightId.isBlank()) {
            return null;
        }
        String key = flightId.trim();
        Node curr = byIdRoot;
        while (curr != null) {
            int cmp = key.compareToIgnoreCase(curr.flight.getFlightId());
            if (cmp == 0) {
                return curr.flight;
            }
            curr = (cmp < 0) ? curr.left : curr.right;
        }
        return null;
    }

    public List<Flight> searchByTimeRange(long startTime, long endTime) {
        List<Flight> result = new ArrayList<>();
        if (startTime > endTime) {
            return result;
        }
        rangeSearch(byTimeRoot, startTime, endTime, result);
        return result;
    }

    public List<Flight> getAllFlights() {
        List<Flight> result = new ArrayList<>(size);
        inOrder(byTimeRoot, result);
        return result;
    }

    public void clear() {
        byTimeRoot = null;
        byIdRoot = null;
        size = 0;
        rotationCount = 0;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int getHeight() {
        return height(byTimeRoot);
    }

    public int getRotationCount() {
        return rotationCount;
    }

    public boolean isBalanced() {
        return checkBalanced(byTimeRoot) && checkBalanced(byIdRoot);
    }

    private Node insertNode(Node node, Flight flight, Comparator<Flight> cmp) {
        if (node == null) {
            return new Node(flight);
        }
        int c = cmp.compare(flight, node.flight);
        if (c < 0) {
            node.left = insertNode(node.left, flight, cmp);
        } else if (c > 0) {
            node.right = insertNode(node.right, flight, cmp);
        } else {
            return node;
        }
        return rebalance(node);
    }

    private Node deleteNode(Node node, Flight target, Comparator<Flight> cmp) {
        if (node == null) {
            return null;
        }
        int c = cmp.compare(target, node.flight);
        if (c < 0) {
            node.left = deleteNode(node.left, target, cmp);
        } else if (c > 0) {
            node.right = deleteNode(node.right, target, cmp);
        } else {
            if (node.left == null || node.right == null) {
                return (node.left != null) ? node.left : node.right;
            }
            Node successor = minNode(node.right);
            node.flight = successor.flight;
            node.right = deleteNode(node.right, successor.flight, cmp);
        }
        return rebalance(node);
    }

    private Node minNode(Node node) {
        Node curr = node;
        while (curr.left != null) {
            curr = curr.left;
        }
        return curr;
    }

    private Node rebalance(Node node) {
        updateHeight(node);
        int balance = getBalance(node);

        // Left Heavy (LL or LR)
        if (balance > 1) {
            if (getBalance(node.left) < 0) {
                node.left = leftRotate(node.left);
            }
            return rightRotate(node);
        }

        // Right Heavy (RR or RL)
        if (balance < -1) {
            if (getBalance(node.right) > 0) {
                node.right = rightRotate(node.right);
            }
            return leftRotate(node); 
        }

        return node;
    }

    private Node rightRotate(Node y) {
        Node x = y.left;
        Node t2 = x.right;

        x.right = y;
        y.left = t2;

        updateHeight(y);
        updateHeight(x);
        rotationCount++;
        return x;
    }

    private Node leftRotate(Node x) {
        Node y = x.right;
        Node t2 = y.left;

        y.left = x;
        x.right = t2;

        updateHeight(x);
        updateHeight(y);
        rotationCount++;
        return y;
    }

    private int height(Node node) {
        return node == null ? 0 : node.height;
    }

    private void updateHeight(Node node) {
        node.height = 1 + Math.max(height(node.left), height(node.right));
    }

    private int getBalance(Node node) {
        return node == null ? 0 : height(node.left) - height(node.right);
    }

    private void rangeSearch(Node node, long startTime, long endTime, List<Flight> out) {
        if (node == null) {
            return;
        }
        long dep = node.flight.getDepartureTime();

        if (dep >= startTime) {
            rangeSearch(node.left, startTime, endTime, out);
        }
        if (dep >= startTime && dep <= endTime) {
            out.add(node.flight);
        }
        if (dep <= endTime) {
            rangeSearch(node.right, startTime, endTime, out);
        }
    }

    private void inOrder(Node node, List<Flight> out) {
        if (node == null) {
            return;
        }
        inOrder(node.left, out);
        out.add(node.flight);
        inOrder(node.right, out);
    }

    private boolean checkBalanced(Node node) {
        if (node == null) {
            return true;
        }
        int bf = getBalance(node);
        int expectedHeight = 1 + Math.max(height(node.left), height(node.right));
        return Math.abs(bf) <= 1
                && node.height == expectedHeight
                && checkBalanced(node.left)
                && checkBalanced(node.right);
    }
}