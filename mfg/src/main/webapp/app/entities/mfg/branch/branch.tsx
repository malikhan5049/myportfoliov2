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

import { getEntities } from './branch.reducer';

export const Branch = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const branchList = useAppSelector(state => state.mfg.branch.entities);
  const loading = useAppSelector(state => state.mfg.branch.loading);
  const totalItems = useAppSelector(state => state.mfg.branch.totalItems);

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
      <h2 id="branch-heading" data-cy="BranchHeading">
        <Translate contentKey="mfgApp.mfgBranch.home.title">Branches</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="mfgApp.mfgBranch.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/mfg/branch/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="mfgApp.mfgBranch.home.createLabel">Create new Branch</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {branchList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="mfgApp.mfgBranch.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('addressEn')}>
                  <Translate contentKey="mfgApp.mfgBranch.addressEn">Address En</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('addressEn')} />
                </th>
                <th className="hand" onClick={sort('addressAr')}>
                  <Translate contentKey="mfgApp.mfgBranch.addressAr">Address Ar</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('addressAr')} />
                </th>
                <th className="hand" onClick={sort('city')}>
                  <Translate contentKey="mfgApp.mfgBranch.city">City</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('city')} />
                </th>
                <th className="hand" onClick={sort('latitude')}>
                  <Translate contentKey="mfgApp.mfgBranch.latitude">Latitude</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('latitude')} />
                </th>
                <th className="hand" onClick={sort('longitude')}>
                  <Translate contentKey="mfgApp.mfgBranch.longitude">Longitude</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('longitude')} />
                </th>
                <th className="hand" onClick={sort('placeId')}>
                  <Translate contentKey="mfgApp.mfgBranch.placeId">Place Id</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('placeId')} />
                </th>
                <th className="hand" onClick={sort('hours')}>
                  <Translate contentKey="mfgApp.mfgBranch.hours">Hours</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('hours')} />
                </th>
                <th className="hand" onClick={sort('verifiedAt')}>
                  <Translate contentKey="mfgApp.mfgBranch.verifiedAt">Verified At</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('verifiedAt')} />
                </th>
                <th>
                  <Translate contentKey="mfgApp.mfgBranch.merchant">Merchant</Translate> <FontAwesomeIcon icon="sort" />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {branchList.map(branch => (
                <tr key={`entity-${branch.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/mfg/branch/${branch.id}`} variant="link" size="sm">
                      {branch.id}
                    </Button>
                  </td>
                  <td>{branch.addressEn}</td>
                  <td>{branch.addressAr}</td>
                  <td>{branch.city}</td>
                  <td>{branch.latitude}</td>
                  <td>{branch.longitude}</td>
                  <td>{branch.placeId}</td>
                  <td>{branch.hours}</td>
                  <td>{branch.verifiedAt ? <TextFormat type="date" value={branch.verifiedAt} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>{branch.merchant ? <Link to={`/mfg/merchant/${branch.merchant.id}`}>{branch.merchant.id}</Link> : ''}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button as={Link as any} to={`/mfg/branch/${branch.id}`} variant="info" size="sm" data-cy="entityDetailsButton">
                        <FontAwesomeIcon icon="eye" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.view">View</Translate>
                        </span>
                      </Button>
                      <Button
                        as={Link as any}
                        to={`/mfg/branch/${branch.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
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
                          (globalThis.location.href = `/mfg/branch/${branch.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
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
              <Translate contentKey="mfgApp.mfgBranch.home.notFound">No Branches found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={branchList && branchList.length > 0 ? '' : 'd-none'}>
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

export default Branch;
