-- Evaluate a complete policy before spending any of its component budgets.
-- Every key in a multi-key call belongs to the same Redis Cluster slot.
local clock = redis.call('TIME')
local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
local cost = tonumber(ARGV[1])
local logic = ARGV[2]
local states, available, selected = {}, {}, {}
local passed, totalWeight, passingWeight = 0, 0, 0
local retry, reset = 0, 0
for i, key in ipairs(KEYS) do
    local offset = 2 + (i - 1) * 4
    local kind = ARGV[offset + 1]
    local capacity = tonumber(ARGV[offset + 2])
    local rate = tonumber(ARGV[offset + 3])
    local weight = tonumber(ARGV[offset + 4])
    local raw = redis.call('GET', key)
    local state = raw and cjson.decode(raw) or {used=0, at=now, events={}}
    local wait = 0
    if kind == 'SLIDING_WINDOW' then
        local active = {}
        state.used = 0
        for _, event in ipairs(state.events) do
            if event[1] > now - 1000 then
                table.insert(active, event)
                state.used = state.used + event[2]
            end
        end
        state.events = active
        local needed = state.used + cost - capacity
        for _, event in ipairs(active) do
            if needed <= 0 then break end
            needed = needed - event[2]
            wait = event[1] + 1000 - now
        end
    elseif kind == 'FIXED_WINDOW' then
        if now >= state.at + 60000 then
            state.at, state.used = now, 0
        end
        wait = state.at + 60000 - now
    else
        -- Token debt preserves fractional refill progress. For a leaky bucket
        -- this is the backlog draining at the configured rate.
        state.used = math.max(0, state.used - math.max(0, now - state.at) * rate / 1000)
        state.at = now
        wait = math.ceil(math.max(0, state.used + cost - capacity) * 1000 / rate)
    end
    states[i] = state
    available[i] = math.max(0, math.floor(capacity - state.used))
    totalWeight = totalWeight + weight
    if available[i] >= cost then
        passed = passed + 1
        passingWeight = passingWeight + weight
        selected[i] = logic ~= 'ANY_CAN_PASS' or passed == 1
    else
        retry = math.max(retry, wait)
    end
end
local allowed = passed == #KEYS
if logic == 'ANY_CAN_PASS' then allowed = passed > 0 end
if logic == 'WEIGHTED_AVERAGE' then allowed = totalWeight > 0 and passingWeight * 2 >= totalWeight end
local remaining = math.huge
for i, key in ipairs(KEYS) do
    local state = states[i]
    local offset = 2 + (i - 1) * 4
    local kind = ARGV[offset + 1]
    local rate = tonumber(ARGV[offset + 3])
    local spend = allowed and selected[i] and cost > 0
    if spend then
        state.used = state.used + cost
        if kind == 'SLIDING_WINDOW' then
            local last = state.events[#state.events]
            if last and last[1] == now then last[2] = last[2] + cost
            else table.insert(state.events, {now, cost}) end
        end
    end
    local ttl = math.ceil(state.used * 1000 / rate)
    if kind == 'FIXED_WINDOW' then ttl = state.at + 60000 - now end
    if kind == 'SLIDING_WINDOW' then
        local last = state.events[#state.events]
        ttl = last and last[1] + 1000 - now or 0
    end
    if spend then redis.call('SET', key, cjson.encode(state), 'PX', math.max(1, ttl)) end
    remaining = math.min(remaining, available[i] - (spend and cost or 0))
    reset = math.max(reset, ttl)
end
return {allowed and 1 or 0, remaining, reset, retry, unpack(available)}
