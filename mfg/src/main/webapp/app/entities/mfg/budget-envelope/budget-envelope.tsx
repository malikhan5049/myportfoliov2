import React, { useEffect, useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import { JhiItemCount, JhiPagination, TextFormat, Translate, getPaginationState } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { faSort, faSortDown, faSortUp } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import { overridePaginationStateWithQueryParams } from 'app/shared/util/entity-utils';
import { ASC, DESC, ITEMS_PER_PAGE, SORT } from 'app/shared/util/pagination.constants';

import { getEntities } from './budget-envelope.reducer';

export const BudgetEnvelope = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const budgetEnvelopeList = useAppSelector(state => state.mfg.budgetEnvelope.entities);
  const loading = useAppSelector(state => state.mfg.budgetEnvelope.loading);
  const totalItems = useAppSelector(state => state.mfg.budgetEnvelope.totalItems);

  const getAllEntities = () => {
    dispatch(
      getEntities({
        page: paginationState.activePage - 1,
        size: paginationState.itemsPerPage,
        sort: `${paginationState.sort},${paginationState.order}`,
      }),
    );
  };

  const sortEntities = () => {
    getAllEntities();
    const endURL = `?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`;
    if (pageLocation.search !== endURL) {
      navigate(`${pageLocation.pathname}${endURL}`);
    }
  };

  useEffect(() => {
    sortEntities();
  }, [paginationState.activePage, paginationState.order, paginationState.sort]);

  useEffect(() => {
    const params = new URLSearchParams(pageLocation.search);
    const page = params.get('page');
    const sort = params.get(SORT);
    if (page && sort) {
      const sortSplit = sort.split(',');
      setPaginationState({
        ...paginationState,
        activePage: +page,
        sort: sortSplit[0],
        order: sortSplit[1],
      });
    }
  }, [pageLocation.search]);

  const sort = p => () => {
    setPaginationState({
      ...paginationState,
      order: paginationState.order === ASC ? DESC : ASC,
      sort: p,
    });
  };

  const handlePagination = currentPage =>
    setPaginationState({
      ...paginationState,
      activePage: currentPage,
    });

  const handleSyncList = () => {
    sortEntities();
  };

  const getSortIconByFieldName = (fieldName: string) => {
    const sortFieldName = paginationState.sort;
    const { order } = paginationState;
    if (sortFieldName !== fieldName) {
      return faSort;
    }
    return order === ASC ? faSortUp : faSortDown;
  };

  return (
    <div>
      <h2 id="budget-envelope-heading" data-cy="BudgetEnvelopeHeading">
        <Translate contentKey="mfgApp.mfgBudgetEnvelope.home.title">Budget Envelopes</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgBudgetEnvelope.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link
            to="/mfg/budget-envelope/new"
            className="btn btn-primary jh-create-entity"
            id="jh-create-entity"
            data-cy="entityCreateButton"
          >
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgBudgetEnvelope.home.createLabel">Create new Budget Envelope</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {budgetEnvelopeList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('userKey')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.userKey">User Key</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('userKey')} />
                </th>
                <th className="hand" onClick={sort('category')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.category">Category</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('category')} />
                </th>
                <th className="hand" onClick={sort('periodStart')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.periodStart">Period Start</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('periodStart')} />
                </th>
                <th className="hand" onClick={sort('periodEnd')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.periodEnd">Period End</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('periodEnd')} />
                </th>
                <th className="hand" onClick={sort('amount')}>
                  <Translate contentKey="mfgApp.mfgBudgetEnvelope.amount">Amount</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('amount')} />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {budgetEnvelopeList.map(budgetEnvelope => (
                <tr key={`entity-${budgetEnvelope.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/budget-envelope/${budgetEnvelope.id}`} variant="link" size="sm">
                      {budgetEnvelope.id}
                    </Button>
                  </td>
                  <td>{budgetEnvelope.userKey}</td>
                  <td>
                    <Translate contentKey={`mfgApp.OfferCategory.${budgetEnvelope.category}`} />
                  </td>
                  <td>
                    {budgetEnvelope.periodStart ? (
                      <TextFormat type="date" value={budgetEnvelope.periodStart} format={APP_DATE_FORMAT} />
                    ) : null}
                  </td>
                  <td>
                    {budgetEnvelope.periodEnd ? <TextFormat type="date" value={budgetEnvelope.periodEnd} format={APP_DATE_FORMAT} /> : null}
                  </td>
                  <td>{budgetEnvelope.amount}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button
                        as={Link as any}
                        to={`/mfg/budget-envelope/${budgetEnvelope.id}`}
                        variant="info"
                        size="sm"
                        data-cy="entityDetailsButton"
                      >
                        <FontAwesomeIcon icon="eye" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.view">View</Translate>
                        </span>
                      </Button>
                      <Button
                        as={Link as any}
                        to={`/mfg/budget-envelope/${budgetEnvelope.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
                        variant="primary"
                        size="sm"
                        data-cy="entityEditButton"
                      >
                        <FontAwesomeIcon icon="pencil-alt" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.edit">Edit</Translate>
                        </span>
                      </Button>
                      <Button
                        onClick={() =>
                          (globalThis.location.href = `/mfg/budget-envelope/${budgetEnvelope.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
                        }
                        variant="danger"
                        size="sm"
                        data-cy="entityDeleteButton"
                      >
                        <FontAwesomeIcon icon="trash" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.delete">Delete</Translate>
                        </span>
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        ) : (
          !loading && (
            <div className="alert alert-warning">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.home.notFound">No Budget Envelopes found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={budgetEnvelopeList && budgetEnvelopeList.length > 0 ? '' : 'd-none'}>
          <div className="justify-content-center d-flex">
            <JhiItemCount page={paginationState.activePage} total={totalItems} itemsPerPage={paginationState.itemsPerPage} i18nEnabled />
          </div>
          <div className="justify-content-center d-flex">
            <JhiPagination
              activePage={paginationState.activePage}
              onSelect={handlePagination}
              maxButtons={5}
              itemsPerPage={paginationState.itemsPerPage}
              totalItems={totalItems}
            />
          </div>
        </div>
      ) : (
        ''
      )}
    </div>
  );
};

export default BudgetEnvelope;
