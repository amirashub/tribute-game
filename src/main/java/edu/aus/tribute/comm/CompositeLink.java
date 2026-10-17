package edu.aus.tribute.comm;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Mixes real and simulated nodes: for example your real LilyPad as POD1 over
 * USB while every other node stays in the simulator. Each node is routed to
 * the link that owns it; anything not assigned goes to the default link.
 */
public class CompositeLink implements NodeLink {

    private final NodeLink defaultLink;
    private final Map<NodeId, NodeLink> routes = new EnumMap<>(NodeId.class);

    public CompositeLink(NodeLink defaultLink) {
        this.defaultLink = defaultLink;
    }

    /** Sends everything for {@code node} through {@code link} instead of the default. */
    public void route(NodeId node, NodeLink link) {
        routes.put(node, link);
    }

    /** True if {@code node} is handled by the default link. */
    public boolean usesDefault(NodeId node) {
        return !routes.containsKey(node);
    }

    private Set<NodeLink> allLinks() {
        Set<NodeLink> links = new LinkedHashSet<>(routes.values());
        links.add(defaultLink);
        return links;
    }

    @Override
    public void setReceiver(LineReceiver receiver) {
        for (NodeLink link : allLinks()) {
            link.setReceiver(receiver);
        }
    }

    @Override
    public void start() throws Exception {
        for (NodeLink link : allLinks()) {
            link.start();
        }
    }

    @Override
    public void send(NodeId target, String line) {
        routes.getOrDefault(target, defaultLink).send(target, line);
    }

    @Override
    public void stop() {
        for (NodeLink link : allLinks()) {
            link.stop();
        }
    }
}
