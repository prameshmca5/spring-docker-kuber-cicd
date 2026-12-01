import React from 'react';
import { ArrowDownLeft, ArrowUpRight } from 'lucide-react';
import { formatCurrency, formatDate, maskNumber } from '../utils/format';

const TransactionRow = ({ tx, accountNumber }) => {
    const credit = tx.type === 'CREDIT';
    return (
        <tr>
            <td>
                <div className="d-flex align-items-center gap-3">
                    <span className={`cb-tx-icon ${credit ? 'credit' : 'debit'}`}>{credit ? <ArrowDownLeft size={17} /> : <ArrowUpRight size={17} />}</span>
                    <div>
                        <div className="fw-semibold">{tx.description || (credit ? 'Credit' : 'Debit')}</div>
                        <div className="text-muted-cb small">{formatDate(tx.timestamp, true)} · {maskNumber(accountNumber)}</div>
                    </div>
                </div>
            </td>
            <td className={`text-end fw-bold ${credit ? 'text-credit' : 'text-debit'}`}>
                {credit ? '+' : '−'}{formatCurrency(tx.amount)}
            </td>
        </tr>
    );
};

export default TransactionRow;
