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

import { getEntities } from './offer-window.reducer';

export const OfferWindow = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const offerWindowList = useAppSelector(state => state.mfg.offerWindow.entities);
  const loading = useAppSelector(state => state.mfg.offerWindow.loading);
  const totalItems = useAppSelector(state => state.mfg.offerWindow.totalItems);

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
      <h2 id="offer-window-heading" data-cy="OfferWindowHeading">
        <Translate contentKey="mfgApp.mfgOfferWindow.home.title">Offer Windows</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgOfferWindow.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/mfg/offer-window/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgOfferWindow.home.createLabel">Create new Offer Window</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {offerWindowList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('validFrom')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.validFrom">Valid From</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('validFrom')} />
                </th>
                <th className="hand" onClick={sort('validTo')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.validTo">Valid To</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('validTo')} />
                </th>
                <th className="hand" onClick={sort('daysOfWeek')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.daysOfWeek">Days Of Week</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('daysOfWeek')} />
                </th>
                <th className="hand" onClick={sort('startTime')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.startTime">Start Time</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('startTime')} />
                </th>
                <th className="hand" onClick={sort('endTime')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.endTime">End Time</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('endTime')} />
                </th>
                <th className="hand" onClick={sort('timezone')}>
                  <Translate contentKey="mfgApp.mfgOfferWindow.timezone">Timezone</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('timezone')} />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgOfferWindow.offer">Offer</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {offerWindowList.map(offerWindow => (
                <tr key={`entity-${offerWindow.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/offer-window/${offerWindow.id}`} variant="link" size="sm">
                      {offerWindow.id}
                    </Button>
                  </td>
                  <td>
                    {offerWindow.validFrom ? <TextFormat type="date" value={offerWindow.validFrom} format={APP_DATE_FORMAT} /> : null}
                  </td>
                  <td>{offerWindow.validTo ? <TextFormat type="date" value={offerWindow.validTo} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>{offerWindow.daysOfWeek}</td>
                  <td>{offerWindow.startTime}</td>
                  <td>{offerWindow.endTime}</td>
                  <td>{offerWindow.timezone}</td>
                  <td>{offerWindow.offer ? <Link to={`/mfg/offer/${offerWindow.offer.id}`}>{offerWindow.offer.id}</Link> : ''}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button
                        as={Link as any}
                        to={`/mfg/offer-window/${offerWindow.id}`}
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
                        to={`/mfg/offer-window/${offerWindow.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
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
                          (globalThis.location.href = `/mfg/offer-window/${offerWindow.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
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
              <Translate contentKey="mfgApp.mfgOfferWindow.home.notFound">No Offer Windows found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={offerWindowList && offerWindowList.length > 0 ? '' : 'd-none'}>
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

export default OfferWindow;
