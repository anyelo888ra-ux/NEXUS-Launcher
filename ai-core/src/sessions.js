'use strict';

const crypto = require('node:crypto');

class SessionStore {
  constructor({ maxSessions = 100, maxMessagesPerSession = 24 } = {}) {
    this.maxSessions = maxSessions;
    this.maxMessagesPerSession = maxMessagesPerSession;
    this.sessions = new Map();
  }

  ensureId(rawId) {
    if (typeof rawId === 'string' && /^[a-zA-Z0-9_-]{4,64}$/.test(rawId.trim())) {
      return rawId.trim();
    }
    return `nx_${crypto.randomBytes(12).toString('hex')}`;
  }

  getHistory(sessionId) {
    const entry = this.sessions.get(sessionId);
    return entry ? [...entry.messages] : [];
  }

  append(sessionId, role, content, remember = true) {
    if (!remember) return;
    const now = Date.now();
    let entry = this.sessions.get(sessionId);
    if (!entry) {
      if (this.sessions.size >= this.maxSessions) {
        const oldestKey = this.sessions.keys().next().value;
        this.sessions.delete(oldestKey);
      }
      entry = { createdAt: now, updatedAt: now, messages: [] };
      this.sessions.set(sessionId, entry);
    }
    entry.updatedAt = now;
    entry.messages.push({
      role: role === 'assistant' ? 'assistant' : 'user',
      content: String(content || '').slice(0, 4000),
      at: now
    });
    if (entry.messages.length > this.maxMessagesPerSession) {
      entry.messages = entry.messages.slice(-this.maxMessagesPerSession);
    }
  }

  clear(sessionId) {
    return this.sessions.delete(sessionId);
  }
}

module.exports = { SessionStore };
