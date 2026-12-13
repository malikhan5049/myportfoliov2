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

import { getEntities } from './commitment.reducer';

export const Commitment = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const commitmentList = useAppSelector(state => state.mfg.commitment.entities);
  const loading = useAppSelector(state => state.mfg.commitment.loading);
  const totalItems = useAppSelector(state => state.mfg.commitment.totalItems);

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
      <h2 id="commitment-heading" data-cy="CommitmentHeading">
        <Translate contentKey="mfgApp.mfgCommitment.home.title">Commitments</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgCommitment.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/mfg/commitment/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgCommitment.home.createLabel">Create new Commitment</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {commitmentList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgCommitment.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('userKey')}>
                  <Translate contentKey="mfgApp.mfgCommitment.userKey">User Key</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('userKey')} />
                </th>
                <th className="hand" onClick={sort('kind')}>
                  <Translate contentKey="mfgApp.mfgCommitment.kind">Kind</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('kind')} />
                </th>
                <th className="hand" onClick={sort('status')}>
                  <Translate contentKey="mfgApp.mfgCommitment.status">Status</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('status')} />
                </th>
                <th className="hand" onClick={sort('startsAt')}>
                  <Translate contentKey="mfgApp.mfgCommitment.startsAt">Starts At</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('startsAt')} />
                </th>
                <th className="hand" onClick={sort('deadline')}>
                  <Translate contentKey="mfgApp.mfgCommitment.deadline">Deadline</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('deadline')} />
                </th>
                <th className="hand" onClick={sort('city')}>
                  <Translate contentKey="mfgApp.mfgCommitment.city">City</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('city')} />
                </th>
                <th className="hand" onClick={sort('budgetAmount')}>
                  <Translate contentKey="mfgApp.mfgCommitment.budgetAmount">Budget Amount</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('budgetAmount')} />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {commitmentList.map(commitment => (
                <tr key={`entity-${commitment.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/commitment/${commitment.id}`} variant="link" size="sm">
                      {commitment.id}
                    </Button>
                  </td>
                  <td>{commitment.userKey}</td>
                  <td>
                    <Translate contentKey={`mfgApp.CommitmentKind.${commitment.kind}`} />
                  </td>
                  <td>{commitment.status}</td>
                  <td>{commitment.startsAt ? <TextFormat type="date" value={commitment.startsAt} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>{commitment.deadline ? <TextFormat type="date" value={commitment.deadline} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>{commitment.city}</td>
                  <td>{commitment.budgetAmount}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button
                        as={Link as any}
                        to={`/mfg/commitment/${commitment.id}`}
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
                        to={`/mfg/commitment/${commitment.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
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
                          (globalThis.location.href = `/mfg/commitment/${commitment.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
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
              <Translate contentKey="mfgApp.mfgCommitment.home.notFound">No Commitments found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={commitmentList && commitmentList.length > 0 ? '' : 'd-none'}>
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

export default Commitment;
