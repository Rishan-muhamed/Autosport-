import json
from decimal import Decimal
from pathlib import Path

from app.domain.product_action import resolve_product_action

CASES = Path(__file__).parents[2] / "contracts" / "product-action-cases.json"


def test_product_action_contract_cases():
    cases = json.loads(CASES.read_text())
    for case in cases:
        actual = resolve_product_action(
            price=Decimal(case["price"]),
            available_for_sale=case["availableForSale"],
            tags=set(case["tags"]),
        )
        assert actual.value == case["expected"], case["name"]
