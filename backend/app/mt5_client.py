from datetime import datetime, timedelta, timezone
from typing import List, Optional, Tuple

from .config import settings
from .models import (
    AccountResponse,
    HistoryDealItem,
    HistoryResponse,
    MarketQuoteResponse,
    Mt5ConnectionStatus,
    PositionItem,
    PositionsResponse,
)
from .security import utc_now_iso

try:
    import MetaTrader5 as mt5
except ImportError:
    mt5 = None


class Mt5Client:
    """
    Direct bridge to the local MetaTrader 5 Desktop terminal on Windows 11.
    Always reads actual MT5 telemetry; returns DISCONNECTED if MT5 is unreachable
    and never fabricates simulated account or market numbers.
    """

    def ensure_connected(self) -> Tuple[bool, Optional[str]]:
        if mt5 is None:
            return False, "MetaTrader5 Python package is not installed on this host"

        terminal_info = mt5.terminal_info()
        if terminal_info is not None and mt5.account_info() is not None:
            return True, None

        init_ok = (
            mt5.initialize(path=settings.mt5_terminal_path)
            if settings.mt5_terminal_path.strip()
            else mt5.initialize()
        )
        if not init_ok:
            err = mt5.last_error()
            return False, f"MT5 terminal disconnected ({err})"

        if mt5.account_info() is None:
            return False, "MT5 initialized but no broker account is logged in"

        return True, None

    def get_account(self) -> AccountResponse:
        connected, err = self.ensure_connected()
        now = utc_now_iso()
        if not connected or mt5 is None:
            return AccountResponse(
                mt5_status=Mt5ConnectionStatus.DISCONNECTED,
                updated_utc=now,
                error=err,
            )

        info = mt5.account_info()
        if info is None:
            return AccountResponse(
                mt5_status=Mt5ConnectionStatus.DISCONNECTED,
                updated_utc=now,
                error="Unable to read MT5 account_info()",
            )

        trade_mode_label = {
            mt5.ACCOUNT_TRADE_MODE_DEMO: "DEMO",
            mt5.ACCOUNT_TRADE_MODE_CONTEST: "CONTEST",
            mt5.ACCOUNT_TRADE_MODE_REAL: "REAL",
        }.get(info.trade_mode, "UNKNOWN")

        return AccountResponse(
            mt5_status=Mt5ConnectionStatus.CONNECTED,
            login=info.login,
            broker_server=info.server,
            currency=info.currency,
            trade_mode=trade_mode_label,
            balance=round(float(info.balance), 2),
            equity=round(float(info.equity), 2),
            margin=round(float(info.margin), 2),
            free_margin=round(float(info.margin_free), 2),
            margin_level_pct=round(float(info.margin_level), 2) if info.margin_level else 0.0,
            floating_pnl=round(float(info.profit), 2),
            leverage=int(info.leverage),
            updated_utc=now,
        )

    def get_positions(self) -> PositionsResponse:
        connected, err = self.ensure_connected()
        now = utc_now_iso()
        if not connected or mt5 is None:
            return PositionsResponse(
                mt5_status=Mt5ConnectionStatus.DISCONNECTED,
                count=0,
                total_floating_pnl=0.0,
                positions=[],
                updated_utc=now,
                error=err,
            )

        raw_positions = mt5.positions_get()
        if raw_positions is None:
            return PositionsResponse(
                mt5_status=Mt5ConnectionStatus.CONNECTED,
                count=0,
                total_floating_pnl=0.0,
                positions=[],
                updated_utc=now,
            )

        items: List[PositionItem] = []
        for p in raw_positions:
            side = "BUY" if p.type == mt5.POSITION_TYPE_BUY else "SELL"
            opened_utc = datetime.fromtimestamp(p.time, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
            items.append(
                PositionItem(
                    ticket=int(p.ticket),
                    symbol=str(p.symbol),
                    side=side,
                    volume_lots=float(p.volume),
                    open_price=float(p.price_open),
                    current_price=float(p.price_current),
                    stop_loss=float(p.sl) if p.sl > 0 else None,
                    take_profit=float(p.tp) if p.tp > 0 else None,
                    unrealized_pnl=round(float(p.profit), 2),
                    swap=round(float(p.swap), 2),
                    opened_at_utc=opened_utc,
                    magic=int(p.magic),
                    comment=str(p.comment or ""),
                )
            )

        total_float = round(sum(item.unrealized_pnl for item in items), 2)
        return PositionsResponse(
            mt5_status=Mt5ConnectionStatus.CONNECTED,
            count=len(items),
            total_floating_pnl=total_float,
            positions=items,
            updated_utc=now,
        )

    def get_history(self, hours: int = 72, limit: int = 50) -> HistoryResponse:
        connected, err = self.ensure_connected()
        now_dt = datetime.now(timezone.utc)
        now = utc_now_iso()
        if not connected or mt5 is None:
            return HistoryResponse(
                mt5_status=Mt5ConnectionStatus.DISCONNECTED,
                count=0,
                deals=[],
                updated_utc=now,
                error=err,
            )

        from_dt = now_dt - timedelta(hours=hours)
        raw_deals = mt5.history_deals_get(from_dt, now_dt)
        if raw_deals is None:
            return HistoryResponse(
                mt5_status=Mt5ConnectionStatus.CONNECTED,
                count=0,
                deals=[],
                updated_utc=now,
            )

        deals: List[HistoryDealItem] = []
        for d in reversed(raw_deals):
            if d.type not in (mt5.DEAL_TYPE_BUY, mt5.DEAL_TYPE_SELL):
                continue
            side = "BUY" if d.type == mt5.DEAL_TYPE_BUY else "SELL"
            if d.entry == mt5.DEAL_ENTRY_IN:
                event_type = "ORDER_FILLED"
                pnl = None
            elif d.entry in (mt5.DEAL_ENTRY_OUT, mt5.DEAL_ENTRY_OUT_BY):
                comment_lower = str(d.comment or "").lower()
                if "tp" in comment_lower:
                    event_type = "TP_HIT"
                elif "sl" in comment_lower:
                    event_type = "SL_HIT"
                else:
                    event_type = "ORDER_CLOSED"
                pnl = round(float(d.profit), 2)
            else:
                event_type = "ORDER_FILLED"
                pnl = round(float(d.profit), 2) if d.profit != 0 else None

            ts = datetime.fromtimestamp(d.time, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
            deals.append(
                HistoryDealItem(
                    id=f"mt5-deal-{d.ticket}",
                    ticket=int(d.ticket),
                    order=int(d.order),
                    event_type=event_type,
                    symbol=str(d.symbol),
                    side=side,
                    volume_lots=float(d.volume),
                    execution_price=float(d.price),
                    realized_pnl=pnl,
                    commission=round(float(d.commission), 2),
                    swap=round(float(d.swap), 2),
                    timestamp_utc=ts,
                    comment=str(d.comment or ""),
                    magic=int(d.magic),
                )
            )
            if len(deals) >= limit:
                break

        return HistoryResponse(
            mt5_status=Mt5ConnectionStatus.CONNECTED,
            count=len(deals),
            deals=deals,
            updated_utc=now,
        )

    def get_market_quote(self, symbol: Optional[str] = None) -> MarketQuoteResponse:
        target_symbol = (symbol or settings.primary_market_symbol).strip() or "XAUUSD"
        connected, err = self.ensure_connected()
        now = utc_now_iso()
        if not connected or mt5 is None:
            return MarketQuoteResponse(
                mt5_status=Mt5ConnectionStatus.DISCONNECTED,
                symbol=target_symbol,
                updated_utc=now,
                error=err,
            )

        mt5.symbol_select(target_symbol, True)
        tick = mt5.symbol_info_tick(target_symbol)
        sym_info = mt5.symbol_info(target_symbol)
        if tick is None:
            return MarketQuoteResponse(
                mt5_status=Mt5ConnectionStatus.CONNECTED,
                symbol=target_symbol,
                updated_utc=now,
                error=f"Symbol {target_symbol} quote unavailable in MT5 Market Watch",
            )

        tick_utc = datetime.fromtimestamp(tick.time, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
        return MarketQuoteResponse(
            mt5_status=Mt5ConnectionStatus.CONNECTED,
            symbol=target_symbol,
            bid=float(tick.bid),
            ask=float(tick.ask),
            last=float(tick.last) if tick.last else float(tick.bid),
            spread_points=int(sym_info.spread) if sym_info is not None else None,
            tick_time_utc=tick_utc,
            updated_utc=now,
        )

    def _verify_demo_guard(self) -> Tuple[bool, Optional[str]]:
        if not settings.botcontrol_demo_only or mt5 is None:
            return True, None
        info = mt5.account_info()
        if info is None:
            return False, "MT5 account not available"
        if info.trade_mode != mt5.ACCOUNT_TRADE_MODE_DEMO:
            return (
                False,
                "Blocked by BOTCONTROL_DEMO_ONLY=true safety guard: active MT5 account is not a Demo account",
            )
        return True, None

    def close_position_by_ticket(self, ticket: int) -> Tuple[bool, str]:
        connected, err = self.ensure_connected()
        if not connected or mt5 is None:
            return False, err or "MT5 disconnected"

        guard_ok, guard_err = self._verify_demo_guard()
        if not guard_ok:
            return False, guard_err or "Blocked by demo-only guard"

        pos_tuple = mt5.positions_get(ticket=ticket)
        if not pos_tuple:
            return False, f"Position #{ticket} not found in MT5"

        pos = pos_tuple[0]
        tick = mt5.symbol_info_tick(pos.symbol)
        if tick is None:
            return False, f"No live tick available for {pos.symbol}"

        close_type = mt5.ORDER_TYPE_SELL if pos.type == mt5.POSITION_TYPE_BUY else mt5.ORDER_TYPE_BUY
        price = tick.bid if pos.type == mt5.POSITION_TYPE_BUY else tick.ask

        request = {
            "action": mt5.TRADE_ACTION_DEAL,
            "symbol": pos.symbol,
            "volume": float(pos.volume),
            "type": close_type,
            "position": int(pos.ticket),
            "price": float(price),
            "deviation": 30,
            "magic": int(pos.magic),
            "comment": "BotControl remote close",
            "type_time": mt5.ORDER_TIME_GTC,
            "type_filling": mt5.ORDER_FILLING_IOC,
        }
        result = mt5.order_send(request)
        if result is None or result.retcode != mt5.TRADE_RETCODE_DONE:
            code = result.retcode if result else mt5.last_error()
            return False, f"MT5 close rejected for #{ticket} (retcode={code})"
        return True, f"Closed MT5 position #{ticket} ({pos.symbol})"

    def close_all_positions(self) -> Tuple[bool, str]:
        connected, err = self.ensure_connected()
        if not connected or mt5 is None:
            return False, err or "MT5 disconnected"

        guard_ok, guard_err = self._verify_demo_guard()
        if not guard_ok:
            return False, guard_err or "Blocked by demo-only guard"

        positions = mt5.positions_get()
        if not positions:
            return True, "No open positions to close in MT5"

        closed = 0
        failures: List[str] = []
        for pos in positions:
            ok, msg = self.close_position_by_ticket(int(pos.ticket))
            if ok:
                closed += 1
            else:
                failures.append(msg)

        if failures:
            return False, f"Closed {closed}/{len(positions)} positions. Errors: {'; '.join(failures)}"
        return True, f"CLOSE ALL completed: closed {closed} MT5 position(s)"


mt5_client = Mt5Client()
