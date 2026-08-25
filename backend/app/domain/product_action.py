from decimal import Decimal
from enum import Enum

QUOTE_ONLY_TAG = "APP_QUOTE_ONLY"


class ProductAction(str, Enum):
    BUY = "buy"
    QUOTE = "quote"
    UNAVAILABLE = "unavailable"


def resolve_product_action(
    *,
    price: Decimal,
    available_for_sale: bool,
    tags: set[str],
) -> ProductAction:
    if QUOTE_ONLY_TAG in tags or price <= Decimal("0"):
        return ProductAction.QUOTE
    if not available_for_sale:
        return ProductAction.UNAVAILABLE
    return ProductAction.BUY
