import React, { useEffect, useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import { JhiItemCount, JhiPagination, TextFormat, Translate, getPaginationState } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { faSort, faSortDown, faSortUp } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_LOCAL_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import { overridePaginationStateWithQueryParams } from 'app/shared/util/entity-utils';
import { ASC, DESC, ITEMS_PER_PAGE, SORT } from 'app/shared/util/pagination.constants';

import { getEntities } from './sale-season.reducer';

export const SaleSeason = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const saleSeasonList = useAppSelector(state => state.mfg.saleSeason.entities);
  const loading = useAppSelector(state => state.mfg.saleSeason.loading);
  const totalItems = useAppSelector(state => state.mfg.saleSeason.totalItems);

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
      <h2 id="sale-season-heading" data-cy="SaleSeasonHeading">
        <Translate contentKey="mfgApp.mfgSaleSeason.home.title">Sale Seasons</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgSaleSeason.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/mfg/sale-season/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgSaleSeason.home.createLabel">Create new Sale Season</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {saleSeasonList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('key')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.key">Key</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('key')} />
                </th>
                <th className="hand" onClick={sort('nameEn')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.nameEn">Name En</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('nameEn')} />
                </th>
                <th className="hand" onClick={sort('nameAr')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.nameAr">Name Ar</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('nameAr')} />
                </th>
                <th className="hand" onClick={sort('startDate')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.startDate">Start Date</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('startDate')} />
                </th>
                <th className="hand" onClick={sort('endDate')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.endDate">End Date</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('endDate')} />
                </th>
                <th className="hand" onClick={sort('region')}>
                  <Translate contentKey="mfgApp.mfgSaleSeason.region">Region</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('region')} />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {saleSeasonList.map(saleSeason => (
                <tr key={`entity-${saleSeason.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/sale-season/${saleSeason.id}`} variant="link" size="sm">
                      {saleSeason.id}
                    </Button>
                  </td>
                  <td>{saleSeason.key}</td>
                  <td>{saleSeason.nameEn}</td>
                  <td>{saleSeason.nameAr}</td>
                  <td>
                    {saleSeason.startDate ? <TextFormat type="date" value={saleSeason.startDate} format={APP_LOCAL_DATE_FORMAT} /> : null}
                  </td>
                  <td>
                    {saleSeason.endDate ? <TextFormat type="date" value={saleSeason.endDate} format={APP_LOCAL_DATE_FORMAT} /> : null}
                  </td>
                  <td>{saleSeason.region}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button
                        as={Link as any}
                        to={`/mfg/sale-season/${saleSeason.id}`}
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
                        to={`/mfg/sale-season/${saleSeason.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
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
                          (globalThis.location.href = `/mfg/sale-season/${saleSeason.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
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
              <Translate contentKey="mfgApp.mfgSaleSeason.home.notFound">No Sale Seasons found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={saleSeasonList && saleSeasonList.length > 0 ? '' : 'd-none'}>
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

export default SaleSeason;
